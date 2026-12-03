package com.librarysaas.security.exception;

public class PiiEncryptionException extends RuntimeException {
    public PiiEncryptionException(String message, Throwable cause) {
        super(message, cause);
    }

    public PiiEncryptionException(String message) {
        super(message);
    }
}
