package com.bluecake.exception;

/**
 * Exception thrown when an operation violates a business rule or resource state (HTTP 409).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }

    public ConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
