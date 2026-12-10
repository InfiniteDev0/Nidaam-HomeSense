package com.nidaam.homesense.web;

import java.util.Map;

/** Every error response: the HTTP status, a sentence for the shopper, and per-field problems for forms. */
public record ApiError(int status, String message, Map<String, String> fields) {

    public static ApiError of(int status, String message) {
        return new ApiError(status, message, Map.of());
    }
}
