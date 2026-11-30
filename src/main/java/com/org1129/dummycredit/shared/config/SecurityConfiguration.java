package com.org1129.dummycredit.shared.config;

import com.org1129.dummycredit.shared.logging.ApiUsageLoggingFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.org1129.dummycredit.shared.api.ApiErrorResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import java.time.Instant;
import org.slf4j.MDC;

@Configuration
public class SecurityConfiguration {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType("application/json");
                            OBJECT_MAPPER.writeValue(response.getOutputStream(), new ApiErrorResponse(
                                    Instant.now().toString(), HttpStatus.UNAUTHORIZED.value(), HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                                    "AUTHENTICATION_REQUIRED", "Autenticación requerida o credenciales inválidas",
                                    request.getRequestURI(), MDC.get("requestId")));
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType("application/json");
                            OBJECT_MAPPER.writeValue(response.getOutputStream(), new ApiErrorResponse(
                                    Instant.now().toString(), HttpStatus.FORBIDDEN.value(), HttpStatus.FORBIDDEN.getReasonPhrase(),
                                    "ROLE_REQUIRED", "Tu usuario no tiene el rol requerido para este endpoint",
                                    request.getRequestURI(), MDC.get("requestId")));
                        }))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/health", "/actuator/health").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/requests", "/api/v1/requests/*", "/api/v1/requests/*/audit").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/requests").hasRole("ADVISOR")
                        .requestMatchers("/api/v1/admin/**").hasRole("OPERATIONS")
                        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/documents").hasRole("ADVISOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/documents/validation").hasRole("OPERATIONS")
                        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/risk-assessment").hasRole("RISK_ANALYST")
                        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/approval").hasRole("CREDIT_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/disbursement").hasRole("OPERATIONS")
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .addFilterBefore(new ApiUsageLoggingFilter(), BasicAuthenticationFilter.class)
                .build();
    }
}
