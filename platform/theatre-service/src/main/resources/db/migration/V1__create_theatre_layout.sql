CREATE TABLE theatre (
    theatre_id UUID PRIMARY KEY,
    name VARCHAR(180) NOT NULL,
    city VARCHAR(100) NOT NULL,
    address VARCHAR(300) NOT NULL,
    timezone VARCHAR(60) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
CREATE INDEX ix_theatre_city_name ON theatre (lower(city), name) WHERE status = 'ACTIVE';

CREATE TABLE screen (
    screen_id UUID PRIMARY KEY,
    theatre_id UUID NOT NULL REFERENCES theatre(theatre_id),
    screen_name VARCHAR(100) NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    format VARCHAR(60) NOT NULL,
    CONSTRAINT uq_screen_name_per_theatre UNIQUE (theatre_id, screen_name)
);
CREATE INDEX ix_screen_theatre ON screen (theatre_id, screen_name);

CREATE TABLE seat (
    seat_id UUID PRIMARY KEY,
    screen_id UUID NOT NULL REFERENCES screen(screen_id),
    row_label VARCHAR(5) NOT NULL,
    seat_number INTEGER NOT NULL CHECK (seat_number > 0),
    seat_type VARCHAR(30) NOT NULL CHECK (seat_type IN ('STANDARD', 'PREMIUM', 'ACCESSIBLE')),
    CONSTRAINT uq_seat_position_per_screen UNIQUE (screen_id, row_label, seat_number)
);
CREATE INDEX ix_seat_screen_order ON seat (screen_id, row_label, seat_number);

INSERT INTO theatre (theatre_id, name, city, address, timezone, status) VALUES
('20000000-0000-0000-0000-000000000001', 'Screenhouse Union Square', 'New York', '12 Union Square, New York, NY', 'America/New_York', 'ACTIVE'),
('20000000-0000-0000-0000-000000000002', 'Screenhouse Brooklyn Heights', 'Brooklyn', '45 Montague St, Brooklyn, NY', 'America/New_York', 'ACTIVE');

INSERT INTO screen (screen_id, theatre_id, screen_name, capacity, format) VALUES
('30000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 'Screen 1', 120, 'DOLBY_ATMOS'),
('30000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000002', 'Screen 1', 100, 'PREMIUM');

INSERT INTO seat (seat_id, screen_id, row_label, seat_number, seat_type)
SELECT ('40000000-0000-0000-0000-' || lpad((n)::text, 12, '0'))::uuid,
       '30000000-0000-0000-0000-000000000001'::uuid, chr(64 + ((n - 1) / 10) + 1), ((n - 1) % 10) + 1,
       CASE WHEN n % 10 IN (0, 9) THEN 'PREMIUM' ELSE 'STANDARD' END
FROM generate_series(1, 40) AS n;

INSERT INTO seat (seat_id, screen_id, row_label, seat_number, seat_type)
SELECT ('41000000-0000-0000-0000-' || lpad((n)::text, 12, '0'))::uuid,
       '30000000-0000-0000-0000-000000000002'::uuid, chr(64 + ((n - 1) / 10) + 1), ((n - 1) % 10) + 1,
       CASE WHEN n % 10 IN (0, 9) THEN 'PREMIUM' ELSE 'STANDARD' END
FROM generate_series(1, 40) AS n;
