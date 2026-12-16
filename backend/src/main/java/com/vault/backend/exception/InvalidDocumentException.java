package com.vault.backend.exception;

/**
 * Thrown when an uploaded file fails extension, size, or content validation.
 */
public class InvalidDocumentException extends RuntimeException {
    public InvalidDocumentException(String message) {
        super(message);
    }
}
