package com.librarysaas.security;

import com.librarysaas.security.exception.ConflictException;
import com.librarysaas.security.exception.FeatureNotEntitledException;
import com.librarysaas.security.exception.InvalidOtpException;
import com.librarysaas.security.exception.InvalidTokenException;
import com.librarysaas.security.exception.OtpMaxAttemptsExceededException;
import com.librarysaas.security.exception.PiiEncryptionException;
import com.librarysaas.security.exception.RateLimitExceededException;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.security.exception.StorageAccessException;
import com.librarysaas.security.exception.TenantAccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Global RFC 7807 ProblemDetail exception handler across filters and controllers.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationErrors(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError err : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(err.getField(), err.getDefaultMessage());
        }
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-error",
                "Request validation failed", "One or more request fields are invalid.", request);
        problem.setProperty("errors", fieldErrors);
        return problem;
    }

    @ExceptionHandler({ConstraintViolationException.class, IllegalArgumentException.class})
    public ProblemDetail handleBadRequest(RuntimeException ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "bad-request",
                "Invalid request", ex.getMessage(), request);
    }

    @ExceptionHandler({InvalidOtpException.class, InvalidTokenException.class, AuthenticationException.class})
    public ProblemDetail handleUnauthorized(RuntimeException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNAUTHORIZED, "unauthorized",
                "Authentication failed", ex.getMessage(), request);
    }

    @ExceptionHandler(FeatureNotEntitledException.class)
    public ProblemDetail handleFeatureNotEntitled(FeatureNotEntitledException ex, HttpServletRequest request) {
        ProblemDetail problem = problem(HttpStatus.FORBIDDEN, "feature-not-entitled",
                "Plan upgrade or quota required", ex.getMessage(), request);
        problem.setProperty("reasonCode", ex.getDecision().reason().name());
        problem.setProperty("effectiveTier", ex.getDecision().effectiveTier().name());
        problem.setProperty("trialExpired", ex.getDecision().trialExpired());
        return problem;
    }

    @ExceptionHandler({AccessDeniedException.class, TenantAccessDeniedException.class, StorageAccessException.class})
    public ProblemDetail handleForbidden(RuntimeException ex, HttpServletRequest request) {
        return problem(HttpStatus.FORBIDDEN, "forbidden",
                "Access denied", ex.getMessage(), request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "not-found",
                "Resource not found", ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "conflict",
                "Conflict detected", ex.getMessage(), request);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleRateLimit(
            RateLimitExceededException ex,
            HttpServletRequest request
    ) {
        ProblemDetail problem = problem(HttpStatus.TOO_MANY_REQUESTS, "rate-limit-exceeded",
                "Too many requests", ex.getMessage(), request);
        problem.setProperty("retryAfterSeconds", ex.getRetryAfterSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()))
                .body(problem);
    }

    @ExceptionHandler(OtpMaxAttemptsExceededException.class)
    public ProblemDetail handleOtpLocked(OtpMaxAttemptsExceededException ex, HttpServletRequest request) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "otp-attempts-exceeded",
                "OTP verification locked", ex.getMessage(), request);
    }

    @ExceptionHandler(PiiEncryptionException.class)
    public ProblemDetail handlePiiError(PiiEncryptionException ex, HttpServletRequest request) {
        log.error("PII encryption/decryption failure at {}: {}", request.getRequestURI(), ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "pii-crypto-error",
                "Invalid encrypted payload", "Unable to verify or process encrypted PII payload.", request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception at {}", request.getRequestURI(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error",
                "Internal server error", "An unexpected error occurred.", request);
    }

    private ProblemDetail problem(
            HttpStatus status,
            String typeSlug,
            String title,
            String detail,
            HttpServletRequest request
    ) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("https://api.libmanager.in/errors/" + typeSlug));
        pd.setTitle(title);
        pd.setInstance(URI.create(request.getRequestURI()));
        pd.setProperty("timestamp", Instant.now());
        return pd;
    }
}
