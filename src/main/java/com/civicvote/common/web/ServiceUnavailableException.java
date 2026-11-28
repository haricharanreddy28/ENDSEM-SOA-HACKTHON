package com.civicvote.common.web;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a downstream service (or a backing store) cannot be reached,
 * so callers get a clean 503 instead of a stack trace.
 */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    public ServiceUnavailableException(String message, Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message, cause);
    }
}
