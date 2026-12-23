package com.smartcold.chatbot;

/** Claude could not answer. The message explains the reason to the user in simple words. */
public class ChatUnavailableException extends RuntimeException {

    public ChatUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
