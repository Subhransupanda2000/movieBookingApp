CREATE TABLE seat_hold (
    hold_id UUID PRIMARY KEY,
    show_id UUID NOT NULL,
    user_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('HELD', 'CONFIRMED', 'RELEASED', 'EXPIRED')),
    currency VARCHAR(3) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_hold_user_idempotency UNIQUE (user_id, idempotency_key)
);
CREATE INDEX ix_hold_expiry ON seat_hold (expires_at) WHERE status = 'HELD';

CREATE TABLE show_seat (
    inventory_seat_id UUID PRIMARY KEY,
    show_id UUID NOT NULL,
    seat_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
    price NUMERIC(10,2) NOT NULL CHECK (price >= 0),
    currency VARCHAR(3) NOT NULL,
    hold_id UUID REFERENCES seat_hold(hold_id),
    hold_expires_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_show_seat UNIQUE (show_id, seat_id),
    CONSTRAINT ck_show_seat_hold CHECK ((status = 'HELD' AND hold_id IS NOT NULL AND hold_expires_at IS NOT NULL) OR status <> 'HELD')
);
CREATE INDEX ix_show_seat_availability ON show_seat (show_id, status, seat_id);
CREATE INDEX ix_show_seat_hold ON show_seat (hold_id) WHERE status = 'HELD';

CREATE TABLE hold_seat (
    hold_seat_id UUID PRIMARY KEY,
    hold_id UUID NOT NULL REFERENCES seat_hold(hold_id),
    seat_id UUID NOT NULL,
    price NUMERIC(10,2) NOT NULL CHECK (price >= 0),
    CONSTRAINT uq_hold_seat UNIQUE (hold_id, seat_id)
);
CREATE INDEX ix_hold_seat_hold ON hold_seat (hold_id, seat_id);

-- References are IDs owned by showtime and theatre services, with no cross-service foreign keys.
WITH show_seats(show_id, screen_prefix, price) AS (
    VALUES
      ('50000000-0000-0000-0000-000000000001'::uuid, '40000000', 16.50::numeric),
      ('50000000-0000-0000-0000-000000000002'::uuid, '40000000', 16.50::numeric),
      ('50000000-0000-0000-0000-000000000003'::uuid, '41000000', 14.00::numeric)
), seats AS (
    SELECT ('40000000-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid AS seat_id, n FROM generate_series(1, 40) n
    UNION ALL
    SELECT ('41000000-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid AS seat_id, n FROM generate_series(1, 40) n
)
INSERT INTO show_seat (inventory_seat_id, show_id, seat_id, status, price, currency)
SELECT md5(show_seats.show_id::text || seats.seat_id::text)::uuid, show_seats.show_id, seats.seat_id, 'AVAILABLE', show_seats.price, 'USD'
FROM show_seats JOIN seats ON left(seats.seat_id::text, 8) = show_seats.screen_prefix;
