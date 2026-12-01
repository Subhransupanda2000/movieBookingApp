CREATE TABLE outbox_event (
    event_id UUID PRIMARY KEY,
    topic VARCHAR(120) NOT NULL,
    event_key VARCHAR(200) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'DISPATCHED', 'DEAD')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until TIMESTAMPTZ,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);
CREATE INDEX ix_outbox_due ON outbox_event (next_attempt_at, created_at) WHERE status = 'PENDING';
CREATE INDEX ix_outbox_expired_lease ON outbox_event (lease_until) WHERE status = 'PROCESSING';
