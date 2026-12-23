package com.smartcold.exception;

import java.time.Instant;
import java.util.Map;

/** Every error response has this shape. */
public record ApiError(Instant timestamp, int status, String message, Map<String, String> fieldErrors) {

    public static ApiError of(int status, String message) {
        return new ApiError(Instant.now(), status, message, Map.of());
    }
}
