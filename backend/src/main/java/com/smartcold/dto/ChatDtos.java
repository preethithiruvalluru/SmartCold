package com.smartcold.dto;

import java.time.Instant;
import java.util.List;

import com.smartcold.entity.ChatMessage;
import jakarta.validation.constraints.*;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record ChatRequest(@Pattern(regexp = "[0-9a-fA-F-]{36}") String conversationId,
                              @NotNull ChatMessage.Mode mode,
                              @NotBlank @Size(max = 1000) String message) {
    }

    /**
     * {@code fromAi} is false when Claude could not be reached. Then {@code reply} is only a list of the live
     * values, and {@code notice} explains why.
     */
    public record ChatReply(String conversationId, String reply, boolean fromAi, String notice, Instant createdAt) {
    }

    public record ChatLine(ChatMessage.Sender sender, ChatMessage.Mode mode, String message, Instant createdAt) {
        public static ChatLine from(ChatMessage m) {
            return new ChatLine(m.getSender(), m.getMode(), m.getMessage(), m.getCreatedAt());
        }
    }

    public record Conversation(String conversationId, List<ChatLine> messages) {
    }

    /** {@code state}: READY, NO_KEY or UNKNOWN (not tried yet). The key itself is never sent to the website. */
    public record ChatStatus(String state, String model) {
    }
}
