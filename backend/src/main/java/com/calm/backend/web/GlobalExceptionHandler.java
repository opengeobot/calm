package com.calm.backend.web;

import java.util.Locale;
import java.util.Map;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private final MessageSource messageSource;

    public GlobalExceptionHandler(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex, Locale locale) {
        if ("FORBIDDEN".equals(ex.getMessage())) {
            String message = messageSource.getMessage("error.forbidden", null, locale);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("code", "FORBIDDEN", "message", message));
        }
        if ("APPROVAL_REQUIRED".equals(ex.getMessage())) {
            String message = messageSource.getMessage("error.approvalRequired", null, locale);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("code", "APPROVAL_REQUIRED", "message", message));
        }
        if ("NOT_FOUND".equals(ex.getMessage())) {
            String message = messageSource.getMessage("error.notfound", null, locale);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("code", "NOT_FOUND", "message", message));
        }
        if ("INVALID_STATUS".equals(ex.getMessage())) {
            String message = messageSource.getMessage("error.invalidStatus", null, locale);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("code", "INVALID_STATUS", "message", message));
        }
        return ResponseEntity.badRequest().body(Map.of("code", "BAD_REQUEST", "message", ex.getMessage()));
    }
}

