package com.org1129.dummycredit.requests.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreditRequest(
        UUID id,
        String creator,
        String teamId,
        String assignedRiskAnalyst,
        long amountCents,
        CreditRequestStatus status,
        boolean suspicious,
        Instant createdAt,
        Instant updatedAt) {

    public BigDecimal amountUsd() {
        return BigDecimal.valueOf(amountCents, 2);
    }
}
