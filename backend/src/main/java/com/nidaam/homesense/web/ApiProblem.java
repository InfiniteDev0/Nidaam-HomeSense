package com.nidaam.homesense.web;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** A request the API understood but will not carry out, with a message safe to show the user. */
public class ApiProblem extends RuntimeException {

    private final HttpStatus status;
    private final Map<String, String> fields;

    public ApiProblem(HttpStatus status, String message) {
        this(status, message, Map.of());
    }

    public ApiProblem(HttpStatus status, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.fields = fields;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Map<String, String> getFields() {
        return fields;
    }

    public static ApiProblem notFound(String message) {
        return new ApiProblem(HttpStatus.NOT_FOUND, message);
    }

    public static ApiProblem conflict(String message) {
        return new ApiProblem(HttpStatus.CONFLICT, message);
    }

    public static ApiProblem badRequest(String message) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, message);
    }

    public static ApiProblem field(String field, String message) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Check the highlighted fields.", Map.of(field, message));
    }
}
