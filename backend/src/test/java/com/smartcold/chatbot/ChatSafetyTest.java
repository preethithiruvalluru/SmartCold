package com.smartcold.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.smartcold.chatbot.ChatTools.Input;
import com.smartcold.entity.ChatMessage;
import org.junit.jupiter.api.Test;

/** Rules that must stay true when somebody changes the chatbot later. */
class ChatSafetyTest {

    @Test
    void everyToolOnlyReads() {
        List<ChatTools.Tool> tools = new ChatTools(null, null, null, null, null, null, null, null).all();
        assertThat(tools).hasSize(8).allSatisfy(tool -> {
            assertThat(tool.name()).startsWith("get_");
            assertThat(tool.parameters().keySet()).containsAll(tool.required());
        });
    }

    @Test
    void everyModeHasTheSafetyRules() {
        for (ChatMessage.Mode mode : ChatMessage.Mode.values()) {
            assertThat(ChatPrompts.system(mode)).contains("You can only read", "Never guess or invent a value",
                    "Never say that a", "Mode: ");
        }
    }

    @Test
    void valuesFromTheModelAreCorrected() {
        Input input = new Input(Map.of("hours", 99999, "code", "  ", "text", 5));
        assertThat(input.number("hours", 6, 1, 168)).isEqualTo(168);
        assertThat(input.number("text", 6, 1, 168)).isEqualTo(5);
        assertThat(input.number("missing", 6, 1, 168)).isEqualTo(6);
        assertThat(input.text("code", null)).isNull();
        assertThat(input.text("text", null)).isEqualTo("5");
    }
}
