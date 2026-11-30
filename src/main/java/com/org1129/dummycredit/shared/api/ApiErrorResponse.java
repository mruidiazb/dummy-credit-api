package com.org1129.dummycredit.shared.api;

public record ApiErrorResponse(
        String timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        String requestId) {
}
