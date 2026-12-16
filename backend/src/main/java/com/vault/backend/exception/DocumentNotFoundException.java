package com.vault.backend.exception;

import java.util.UUID;

/**
 * Thrown when a requested document record does not exist in RDS.
 */
public class DocumentNotFoundException extends RuntimeException {
    public DocumentNotFoundException(UUID id) {
        super("Document not found: " + id);
    }
}
