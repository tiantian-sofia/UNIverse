package com.example.backend.exception;

/**
 * Thrown when a request contains invalid parameters or violates business rules.
 * Maps to HTTP 400.
 */
public class InvalidRequestException extends RuntimeException {

    private final String field;

    public InvalidRequestException(String message) {
        super(message);
        this.field = null;
    }

    public InvalidRequestException(String field, String message) {
        super(String.format("Invalid value for '%s': %s", field, message));
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
