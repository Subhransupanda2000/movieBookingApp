CREATE TABLE booking (
    booking_id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    show_id UUID NOT NULL,
    inventory_hold_id UUID,
    status VARCHAR(24) NOT NULL CHECK (status IN ('CREATING', 'PENDING_PAYMENT', 'CONFIRMED', 'FAILED', 'EXPIRED', 'CANCELLED')),
    total_amount NUMERIC(10,2),
    currency VARCHAR(3),
    idempotency_key VARCHAR(128) NOT NULL,
    expires_at TIMESTAMPTZ,
    payment_reference VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_booking_user_idempotency UNIQUE (user_id, idempotency_key),
    CONSTRAINT uq_booking_inventory_hold UNIQUE (inventory_hold_id)
);
CREATE INDEX ix_booking_user_created ON booking (user_id, created_at DESC);
CREATE INDEX ix_booking_pending_expiry ON booking (expires_at) WHERE status = 'PENDING_PAYMENT';
CREATE UNIQUE INDEX uq_booking_payment_reference ON booking (payment_reference) WHERE payment_reference IS NOT NULL;

CREATE TABLE booking_item (
    booking_item_id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES booking(booking_id) ON DELETE CASCADE,
    seat_id UUID NOT NULL,
    unit_price NUMERIC(10,2),
    CONSTRAINT uq_booking_seat UNIQUE (booking_id, seat_id)
);
CREATE INDEX ix_booking_item_booking ON booking_item (booking_id, seat_id);
