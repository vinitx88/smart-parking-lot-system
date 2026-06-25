package com.parkinglot.exception;

import java.time.Instant;
import java.util.List;

/**
 * Uniform error body returned for every failed request.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        List<String> details
) {

    public static ApiError of(int status, String error, String message, List<String> details) {
        return new ApiError(Instant.now(), status, error, message, details);
    }
}
