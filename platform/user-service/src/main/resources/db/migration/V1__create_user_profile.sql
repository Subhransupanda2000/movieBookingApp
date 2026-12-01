CREATE TABLE user_profile (
    user_id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    phone VARCHAR(32),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_user_profile_updated ON user_profile (updated_at DESC);
