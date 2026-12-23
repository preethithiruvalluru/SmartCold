package com.smartcold.chatbot;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.smartcold.chatbot.ClaudeClient.Turn;
import com.smartcold.config.SmartColdProperties;
import com.smartcold.dto.ChatDtos.*;
import com.smartcold.entity.ChatMessage;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.ChatMessageRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Conversations: who asks, what was said before, and saving question and answer. */
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final int REMEMBERED_MESSAGES = 12;
    private static final int LONGEST_CONVERSATION = 200;
    private static final Duration NEW_AFTER = Duration.ofHours(24);

    private final ChatMessageRepository messages;
    private final ClaudeClient claude;
    private final ChatTools tools;
    private final LiveSituation situation;
    private final AccessService access;
    private final SmartColdProperties properties;
    private final TransactionTemplate transaction;
    private final JsonMapper json;

    private final Set<Long> waiting = ConcurrentHashMap.newKeySet();

    public ChatStatus status() {
        return new ChatStatus(claude.state(), claude.model());
    }

    /** The running conversation of this user. After a day of silence a new one begins. */
    @Transactional(readOnly = true)
    public Conversation current() {
        Long userId = access.currentUserId();
        return messages.findFirstByUserIdAndClearedAtIsNullOrderByIdDesc(userId)
                .filter(last -> last.getCreatedAt().isAfter(Instant.now().minus(NEW_AFTER)))
                .map(last -> new Conversation(last.getConversationId(),
                        history(userId, last.getConversationId(), LONGEST_CONVERSATION).stream()
                                .map(ChatLine::from).toList()))
                .orElseGet(() -> new Conversation(null, List.of()));
    }

    public ChatReply ask(ChatRequest request) {
        Long userId = access.currentUserId();
        int most = properties.chat().questionsPerHour();
        if (messages.countByUserIdAndSenderAndCreatedAtAfter(userId, ChatMessage.Sender.USER,
                Instant.now().minus(Duration.ofHours(1))) >= most) {
            throw ApiException.tooManyRequests("You can ask " + most + " questions per hour. Please try again later.");
        }
        if (!waiting.add(userId)) {
            throw ApiException.conflict("Please wait for the answer to your last question");
        }
        try {
            String conversationId = request.conversationId() == null ? UUID.randomUUID().toString()
                    : request.conversationId().toLowerCase();
            String question = request.message().trim();
            try {
                String answer = claude.ask(ChatPrompts.system(request.mode()),
                        history(userId, conversationId, REMEMBERED_MESSAGES).stream()
                                .map(m -> new Turn(m.getSender() == ChatMessage.Sender.USER, m.getMessage())).toList(),
                        context(request.mode()), question);
                save(userId, conversationId, request.mode(), question, answer);
                return new ChatReply(conversationId, answer, true, null, Instant.now());
            } catch (ChatUnavailableException e) {
                // Not saved, because it is no answer to the question
                return new ChatReply(conversationId, situation.text(), false, e.getMessage(), Instant.now());
            }
        } finally {
            waiting.remove(userId);
        }
    }

    /** Hides the conversation. The rows stay in the database with the time of clearing. */
    public void clear(String conversationId) {
        transaction.executeWithoutResult(status ->
                messages.clear(access.currentUserId(), conversationId, Instant.now()));
    }

    /** No names and no email addresses: Claude gets only the role. */
    private String context(ChatMessage.Mode mode) {
        String text = "Time now: " + tools.time(Instant.now()) + "\nRole of the user: "
                + access.currentUser().getRole().name().replace('_', ' ');
        return mode == ChatMessage.Mode.EMERGENCY
                ? text + "\nCurrent situation: " + json.writeValueAsString(tools.situation()) : text;
    }

    /** The newest messages, oldest first, beginning with a question. */
    private List<ChatMessage> history(Long userId, String conversationId, int most) {
        return messages.findByUserIdAndConversationIdAndClearedAtIsNullOrderByIdDesc(userId, conversationId,
                        Limit.of(most)).reversed().stream()
                .dropWhile(m -> m.getSender() != ChatMessage.Sender.USER).toList();
    }

    private void save(Long userId, String conversationId, ChatMessage.Mode mode, String question, String answer) {
        messages.saveAll(List.of(
                message(userId, conversationId, mode, ChatMessage.Sender.USER, question),
                message(userId, conversationId, mode, ChatMessage.Sender.ASSISTANT, answer)));
    }

    private static ChatMessage message(Long userId, String conversationId, ChatMessage.Mode mode,
                                       ChatMessage.Sender sender, String text) {
        ChatMessage message = new ChatMessage();
        message.setUserId(userId);
        message.setConversationId(conversationId);
        message.setMode(mode);
        message.setSender(sender);
        message.setMessage(text);
        return message;
    }
}
