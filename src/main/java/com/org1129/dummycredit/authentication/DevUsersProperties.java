package com.org1129.dummycredit.authentication;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;
import java.util.Set;

@ConfigurationProperties(prefix = "app.security.users")
public record DevUsersProperties(Map<String, Account> accounts) {
    public Account account(String key) {
        Account account = accounts.get(key);
        if (account == null) {
            throw new IllegalStateException("Missing development account configuration: " + key);
        }
        return account;
    }

    public boolean hasRole(String username, String role) {
        return accounts.values().stream()
                .anyMatch(account -> account.username().equals(username) && account.roles().contains(role));
    }

    public record Account(String username, String password, Set<String> roles) {
    }
}
