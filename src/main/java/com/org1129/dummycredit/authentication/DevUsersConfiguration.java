package com.org1129.dummycredit.authentication;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.util.Assert;

import java.util.List;
import java.util.Set;

@Configuration
@EnableConfigurationProperties(DevUsersProperties.class)
public class DevUsersConfiguration {
    @Bean
    UserDetailsService devUserDetailsService(DevUsersProperties properties) {
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        List<UserDetails> users = properties.accounts().values().stream()
                .map(account -> {
                    Assert.hasText(account.username(), "Development account username must be configured");
                    Assert.isTrue(account.username().matches("[A-Za-z0-9_-]{3,120}"),
                            "Development usernames must contain only letters, numbers, _ or -");
                    Assert.hasText(account.password(), "Development account password must be configured in .env");
                    Assert.notEmpty(account.roles(), "Development account must have at least one role");
                    return User.withUsername(account.username())
                            .password(encoder.encode(account.password()))
                            .roles(account.roles().toArray(String[]::new))
                            .build();
                })
                .toList();

        Set<String> usernames = users.stream().map(UserDetails::getUsername).collect(java.util.stream.Collectors.toSet());
        Assert.isTrue(usernames.size() == users.size(), "Development usernames must be unique");
        return new InMemoryUserDetailsManager(users.toArray(UserDetails[]::new));
    }
}
