CREATE TABLE movie_review (
    review_id UUID PRIMARY KEY,
    movie_id UUID NOT NULL,
    user_id UUID NOT NULL,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    title VARCHAR(120) NOT NULL,
    body TEXT NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'HIDDEN')),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    moderation_note VARCHAR(1000),
    moderated_by UUID,
    moderated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_review_movie_user UNIQUE (movie_id, user_id)
);
CREATE INDEX ix_review_movie_public ON movie_review (movie_id, created_at DESC) WHERE status = 'PUBLISHED';
CREATE INDEX ix_review_pending_moderation ON movie_review (created_at) WHERE status = 'PENDING';
CREATE INDEX ix_review_user_recent ON movie_review (user_id, created_at DESC);
