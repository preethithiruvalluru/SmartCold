package com.smartcold.chatbot;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.RequestOptions;
import com.anthropic.errors.*;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.*;
import com.smartcold.chatbot.ChatTools.Input;
import com.smartcold.chatbot.ChatTools.Tool;
import com.smartcold.config.SmartColdProperties;
import com.smartcold.exception.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Asks Claude, and runs the look-ups that Claude requests until there is an answer. */
@Component
@Slf4j
class ClaudeClient {

    /** An earlier message of the conversation. */
    record Turn(boolean user, String text) {
    }

    private static final int MOST_ROUNDS = 8;
    private static final int LONGEST_RESULT = 40_000;

    private final SmartColdProperties.Chat settings;
    private final ChatTools tools;
    private final JsonMapper json;
    private final AnthropicClient claude;
    private volatile String state;

    ClaudeClient(SmartColdProperties properties, ChatTools tools, JsonMapper json) {
        this.settings = properties.chat();
        this.tools = tools;
        this.json = json;
        boolean hasKey = !settings.apiKey().isBlank();
        // Without a key, the library also looks for a sign-in made with "ant auth login"
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder().fromEnv();
        if (hasKey) {
            builder.apiKey(settings.apiKey());
        }
        if (!settings.baseUrl().isBlank()) {
            builder.baseUrl(settings.baseUrl());
        }
        this.claude = builder.timeout(Duration.ofSeconds(90)).maxRetries(2).build();
        this.state = hasKey ? "READY" : "UNKNOWN";
    }

    String state() {
        return state;
    }

    /**
     * Without a key there may still be a sign-in on this computer. A request without any user data finds out,
     * so no question is ever sent when nobody is signed in.
     */
    @EventListener(ApplicationReadyEvent.class)
    void checkLogin() {
        if (!"UNKNOWN".equals(state)) {
            return;
        }
        Thread.startVirtualThread(this::tryLogin);
    }

    private synchronized void tryLogin() {
        if (!"UNKNOWN".equals(state)) {
            return;
        }
        try {
            claude.models().retrieve(settings.model(), RequestOptions.builder().timeout(Duration.ofSeconds(10)).build());
            state = "READY";
        } catch (UnauthorizedException | NoCredentialsException | CredentialResolutionException e) {
            state = "NO_KEY";
            log.info("The chatbot has no Claude API key. It shows only live values.");
        } catch (AnthropicException e) {
            log.info("Claude cannot be reached at the moment: {}", e.getMessage());
        }
    }

    String model() {
        return settings.model();
    }

    String ask(String system, List<Turn> history, String context, String question) {
        tryLogin();
        if ("NO_KEY".equals(state)) {
            throw new ChatUnavailableException("The AI is not set up yet: the backend has no Claude API key.", null);
        }
        try {
            String answer = converse(system, history, context, question);
            state = "READY";
            return answer;
        } catch (UnauthorizedException | PermissionDeniedException e) {
            throw unavailable("Claude refused the API key. An administrator must check it.", e);
        } catch (PaymentRequiredException e) {
            throw unavailable("The Claude account has no credit left.", e);
        } catch (RateLimitException | OverloadedException e) {
            throw unavailable("Claude is very busy at the moment. Please try again in a minute.", e);
        } catch (BadRequestException e) {
            throw unavailable(String.valueOf(e.getMessage()).contains("credit balance")
                    ? "The Claude account has no credit left."
                    : "Claude could not process this request. The backend log has the details.", e);
        } catch (AnthropicException e) {
            throw unavailable("Claude cannot be reached at the moment. Check the internet connection.", e);
        }
    }

    private String converse(String system, List<Turn> history, String context, String question) {
        List<Tool> available = tools.all();
        MessageCreateParams.Builder request = MessageCreateParams.builder()
                .model(settings.model())
                .maxTokens(8000L)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.of(settings.effort())).build())
                // The instructions and tools are the same every time. Reusing them costs less.
                .systemOfBetaTextBlockParams(List.of(BetaTextBlockParam.builder().text(system)
                        .cacheControl(BetaCacheControlEphemeral.builder().build()).build()))
                .cacheControl(BetaCacheControlEphemeral.builder().build());
        if (!settings.model().contains("haiku")) {
            // If a safety filter stops a harmless question by mistake, another Claude model answers it
            request.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault();
        }
        available.forEach(tool -> request.addTool(describe(tool)));
        history.forEach(turn -> {
            if (turn.user()) {
                request.addUserMessage(turn.text());
            } else {
                request.addAssistantMessage(turn.text());
            }
        });
        request.addUserMessage("<context>\n" + context + "\n</context>\n\n" + question);

        long tokensIn = 0;
        long tokensOut = 0;
        for (int round = 1; round <= MOST_ROUNDS; round++) {
            BetaMessage message = claude.beta().messages().create(request.build());
            BetaUsage usage = message.usage();
            tokensIn += usage.inputTokens() + usage.cacheCreationInputTokens().orElse(0L)
                    + usage.cacheReadInputTokens().orElse(0L);
            tokensOut += usage.outputTokens();
            BetaStopReason stop = message.stopReason().orElse(BetaStopReason.END_TURN);

            if (stop.equals(BetaStopReason.TOOL_USE)) {
                // The whole message goes back unchanged, then the results of all look-ups in one message
                request.addMessage(message);
                request.addUserMessageOfContentBlockParams(message.content().stream()
                        .flatMap(block -> block.toolUse().stream())
                        .map(call -> BetaContentBlockParam.ofToolResult(run(call, available))).toList());
                continue;
            }
            if (stop.equals(BetaStopReason.PAUSE_TURN)) {
                request.addMessage(message);
                continue;
            }
            log.info("Chat answer: {} rounds, {} tokens in, {} out", round, tokensIn, tokensOut);
            if (stop.equals(BetaStopReason.REFUSAL)) {
                return "I cannot answer this question. Please ask it in another way.";
            }
            String text = String.join("\n", new ArrayList<>(message.content().stream()
                    .flatMap(block -> block.text().stream()).map(BetaTextBlock::text).toList())).strip();
            if (text.isEmpty()) {
                throw unavailable("Claude gave no answer. Please try again.", null);
            }
            return stop.equals(BetaStopReason.MAX_TOKENS) ? text + "\n\n(The answer was too long and ends here.)" : text;
        }
        throw unavailable("This question needed too many look-ups. Please ask a smaller question.", null);
    }

    private static BetaTool describe(Tool tool) {
        BetaTool.InputSchema.Properties.Builder parameters = BetaTool.InputSchema.Properties.builder();
        tool.parameters().forEach((name, schema) -> parameters.putAdditionalProperty(name, JsonValue.from(schema)));
        return BetaTool.builder().name(tool.name()).description(tool.description())
                .inputSchema(BetaTool.InputSchema.builder().properties(parameters.build()).required(tool.required())
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false)).build())
                .build();
    }

    /** A failed look-up goes back to Claude as an error, so the answer can say that the value is not available. */
    private BetaToolResultBlockParam run(BetaToolUseBlock call, List<Tool> available) {
        BetaToolResultBlockParam.Builder result = BetaToolResultBlockParam.builder().toolUseId(call.id());
        try {
            Tool tool = available.stream().filter(t -> t.name().equals(call.name())).findFirst()
                    .orElseThrow(() -> ApiException.notFound("There is no tool " + call.name()));
            Map<?, ?> input = call._input().convert(Map.class);
            String text = json.writeValueAsString(tool.action().apply(new Input(input == null ? Map.of() : input)));
            log.debug("Chat look-up {}", call.name());
            return result.content(text.length() <= LONGEST_RESULT ? text
                    : text.substring(0, LONGEST_RESULT) + " ... (cut off, ask for a shorter time)").build();
        } catch (ApiException e) {
            return result.content(e.getMessage()).isError(true).build();
        } catch (RuntimeException e) {
            log.error("Chat look-up {} failed", call.name(), e);
            return result.content("This information is not available because of an internal error.").isError(true)
                    .build();
        }
    }

    private static ChatUnavailableException unavailable(String reason, Exception cause) {
        log.warn("Chatbot: {} {}", reason, cause == null ? ""
                : String.valueOf(cause.getMessage()).lines().findFirst().orElse(""));
        return new ChatUnavailableException(reason, cause);
    }
}
