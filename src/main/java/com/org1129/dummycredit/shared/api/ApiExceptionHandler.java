package com.org1129.dummycredit.shared.api;

import com.org1129.dummycredit.authorization.AuthorizationServiceUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiErrorResponse> handleResponseStatus(ResponseStatusException exception, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        String code = status == HttpStatus.FORBIDDEN ? "AUTHORIZATION_DENIED" : status.name();
        String message = exception.getReason() == null ? status.getReasonPhrase() : exception.getReason();
        return response(status, code, message, request);
    }

    @ExceptionHandler(AuthorizationServiceUnavailableException.class)
    ResponseEntity<ApiErrorResponse> handleAuthorizationUnavailable(
            AuthorizationServiceUnavailableException exception, HttpServletRequest request) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "AUTHORIZATION_SERVICE_UNAVAILABLE",
                "No fue posible verificar los permisos en este momento", request);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String code, String message, HttpServletRequest request) {
        var body = new ApiErrorResponse(Instant.now().toString(), status.value(), status.getReasonPhrase(), code,
                message, request.getRequestURI(), MDC.get("requestId"));
        return ResponseEntity.status(status).body(body);
    }
}
