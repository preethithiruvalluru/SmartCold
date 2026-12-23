package com.smartcold.controller;

import com.smartcold.chatbot.ChatService;
import com.smartcold.dto.ChatDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** The SmartCold assistant. It can read data with the rights of the logged-in user, and change nothing. */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chat;

    @GetMapping("/status")
    public ChatStatus status() {
        return chat.status();
    }

    /** The running conversation, to continue after the page was loaded again. */
    @GetMapping
    public Conversation current() {
        return chat.current();
    }

    @PostMapping
    public ChatReply ask(@Valid @RequestBody ChatRequest request) {
        return chat.ask(request);
    }

    @DeleteMapping("/{conversationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable String conversationId) {
        chat.clear(conversationId);
    }
}
