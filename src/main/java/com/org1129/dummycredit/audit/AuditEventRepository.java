package com.org1129.dummycredit.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

@Repository
public class AuditEventRepository {
    private static final RowMapper<AuditEvent> ROW_MAPPER = (rs, rowNum) -> new AuditEvent(
            rs.getObject("id", UUID.class),
            rs.getObject("request_id", UUID.class),
            rs.getString("actor_username"),
            rs.getString("action"),
            rs.getString("previous_status"),
            rs.getString("new_status"),
            rs.getString("details"),
            rs.getTimestamp("occurred_at").toInstant());

    private final JdbcTemplate jdbc;

    public AuditEventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void append(AuditEvent event) {
        jdbc.update("""
                        INSERT INTO audit_events
                        (id, request_id, actor_username, action, previous_status, new_status, details, occurred_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                event.id(), event.requestId(), event.actorUsername(), event.action(),
                event.previousStatus(), event.newStatus(), event.details(), Timestamp.from(event.occurredAt()));
    }

    public List<AuditEvent> findByRequestId(UUID requestId) {
        return jdbc.query("SELECT * FROM audit_events WHERE request_id = ? ORDER BY occurred_at, id", ROW_MAPPER, requestId);
    }
}
