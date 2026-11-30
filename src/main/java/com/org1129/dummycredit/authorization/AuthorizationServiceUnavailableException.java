package com.org1129.dummycredit.authorization;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class AuthorizationServiceUnavailableException extends RuntimeException {
    public AuthorizationServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
