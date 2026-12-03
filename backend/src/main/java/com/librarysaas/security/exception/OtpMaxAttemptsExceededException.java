package com.librarysaas.security.exception;

public class OtpMaxAttemptsExceededException extends RuntimeException {
    public OtpMaxAttemptsExceededException(String message) {
        super(message);
    }
}
