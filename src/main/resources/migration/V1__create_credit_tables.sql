CREATE TABLE IF NOT EXISTS credit_requests (
    id UUID PRIMARY KEY,
    creator VARCHAR(120) NOT NULL,
    team_id VARCHAR(120) NOT NULL,
    assigned_risk_analyst VARCHAR(120),
    amount_cents BIGINT NOT NULL CHECK (amount_cents > 0),
    status VARCHAR(40) NOT NULL,
    suspicious BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_credit_requests_creator ON credit_requests(creator);
CREATE INDEX IF NOT EXISTS idx_credit_requests_team ON credit_requests(team_id);
CREATE INDEX IF NOT EXISTS idx_credit_requests_status ON credit_requests(status);
CREATE INDEX IF NOT EXISTS idx_credit_requests_risk_analyst ON credit_requests(assigned_risk_analyst);

CREATE TABLE IF NOT EXISTS audit_events (
    id UUID PRIMARY KEY,
    request_id UUID NOT NULL REFERENCES credit_requests(id),
    actor_username VARCHAR(120) NOT NULL,
    action VARCHAR(80) NOT NULL,
    previous_status VARCHAR(40),
    new_status VARCHAR(40),
    details TEXT NOT NULL DEFAULT '{}',
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_audit_events_request_time ON audit_events(request_id, occurred_at);
