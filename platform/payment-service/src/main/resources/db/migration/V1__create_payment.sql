CREATE TABLE payment (
    payment_id UUID PRIMARY KEY,
    booking_id UUID NOT NULL,
    user_id UUID NOT NULL,
    amount NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('PROCESSING', 'SUCCEEDED', 'FAILED', 'RECONCILIATION_REQUIRED')),
    idempotency_key VARCHAR(128) NOT NULL,
    provider_reference VARCHAR(160),
    provider_message VARCHAR(300),
    booking_notified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_payment_user_idempotency UNIQUE (user_id, idempotency_key),
    CONSTRAINT uq_payment_booking UNIQUE (booking_id)
);
CREATE UNIQUE INDEX uq_payment_provider_reference ON payment (provider_reference) WHERE provider_reference IS NOT NULL;
CREATE INDEX ix_payment_notification_retry ON payment (updated_at) WHERE booking_notified_at IS NULL AND status IN ('SUCCEEDED','FAILED');
CREATE INDEX ix_payment_user_created ON payment (user_id, created_at DESC);
