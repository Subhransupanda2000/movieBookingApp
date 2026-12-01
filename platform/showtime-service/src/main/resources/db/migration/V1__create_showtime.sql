CREATE TABLE showtime (
    show_id UUID PRIMARY KEY,
    movie_id UUID NOT NULL,
    screen_id UUID NOT NULL,
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    base_price NUMERIC(10,2) NOT NULL CHECK (base_price >= 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_showtime_duration CHECK (end_time > start_time),
    CONSTRAINT uq_screen_start_time UNIQUE (screen_id, start_time)
);
CREATE INDEX ix_showtime_movie_start ON showtime (movie_id, start_time) WHERE status = 'SCHEDULED';
CREATE INDEX ix_showtime_screen_start ON showtime (screen_id, start_time);

-- IDs are references owned by the movie and theatre services. These are intentionally not cross-service foreign keys.
INSERT INTO showtime (show_id, movie_id, screen_id, start_time, end_time, base_price, currency, status) VALUES
('50000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', now() + interval '1 day', now() + interval '1 day 2 hours 46 minutes', 16.50, 'USD', 'SCHEDULED'),
('50000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', now() + interval '1 day 4 hours', now() + interval '1 day 6 hours 46 minutes', 16.50, 'USD', 'SCHEDULED'),
('50000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000002', now() + interval '2 days', now() + interval '2 days 1 hour 36 minutes', 14.00, 'USD', 'SCHEDULED');
