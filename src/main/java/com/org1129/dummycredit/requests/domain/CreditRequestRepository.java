package com.org1129.dummycredit.requests.domain;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CreditRequestRepository {
    private static final RowMapper<CreditRequest> ROW_MAPPER = (rs, rowNum) -> new CreditRequest(
            rs.getObject("id", UUID.class),
            rs.getString("creator"),
            rs.getString("team_id"),
            rs.getString("assigned_risk_analyst"),
            rs.getLong("amount_cents"),
            CreditRequestStatus.valueOf(rs.getString("status")),
            rs.getBoolean("suspicious"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbc;

    public CreditRequestRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(CreditRequest request) {
        jdbc.update("""
                        INSERT INTO credit_requests
                        (id, creator, team_id, assigned_risk_analyst, amount_cents, status, suspicious, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                request.id(), request.creator(), request.teamId(), request.assignedRiskAnalyst(),
                request.amountCents(), request.status().name(), request.suspicious(),
                Timestamp.from(request.createdAt()), Timestamp.from(request.updatedAt()));
    }

    public void update(CreditRequest request) {
        int changed = jdbc.update("""
                        UPDATE credit_requests
                        SET team_id = ?, assigned_risk_analyst = ?, status = ?, suspicious = ?, updated_at = ?
                        WHERE id = ?
                        """,
                request.teamId(), request.assignedRiskAnalyst(), request.status().name(), request.suspicious(),
                Timestamp.from(request.updatedAt()), request.id());
        if (changed != 1) {
            throw new IllegalStateException("Credit request was not updated: " + request.id());
        }
    }

    public Optional<CreditRequest> findById(UUID id) {
        return jdbc.query("SELECT * FROM credit_requests WHERE id = ?", ROW_MAPPER, id).stream().findFirst();
    }

    public Optional<CreditRequest> findByIdForUpdate(UUID id) {
        return jdbc.query("SELECT * FROM credit_requests WHERE id = ? FOR UPDATE", ROW_MAPPER, id).stream().findFirst();
    }

    public List<CreditRequest> findAll() {
        return jdbc.query("SELECT * FROM credit_requests ORDER BY created_at DESC", ROW_MAPPER);
    }
}
