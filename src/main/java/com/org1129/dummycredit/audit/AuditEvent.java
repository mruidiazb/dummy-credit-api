package com.org1129.dummycredit.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditEvent(
        UUID id,
        UUID requestId,
        String actorUsername,
        String action,
        String previousStatus,
        String newStatus,
        String details,
        Instant occurredAt) {
}
