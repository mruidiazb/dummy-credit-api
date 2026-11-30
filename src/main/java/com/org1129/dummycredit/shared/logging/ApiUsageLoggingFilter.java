package com.org1129.dummycredit.shared.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

public class ApiUsageLoggingFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(ApiUsageLoggingFilter.class);

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        long startedAt = System.nanoTime();
        MDC.put("requestId", requestId);
        response.setHeader("X-Request-Id", requestId);
        String outcome = "completed";

        try {
            filterChain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            outcome = "error";
            throw e;
        } finally {
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            if (outcome.equals("completed")) {
                outcome = response.getStatus() >= 500 ? "error" : response.getStatus() >= 400 ? "rejected" : "success";
            }
            log.info("HTTP request method={} path={} status={} outcome={} durationMs={}",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), outcome, durationMs);
            MDC.remove("requestId");
        }
    }
}
