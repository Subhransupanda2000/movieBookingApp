CREATE TABLE recommendation_movie (
    movie_id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    language VARCHAR(60) NOT NULL,
    genre VARCHAR(40) NOT NULL,
    rating NUMERIC(3,1),
    release_date DATE,
    status VARCHAR(20) NOT NULL,
    source_version BIGINT NOT NULL CHECK (source_version >= 0),
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_recommendation_movie_public_genre ON recommendation_movie (lower(genre), movie_id) WHERE status = 'PUBLISHED';
CREATE INDEX ix_recommendation_movie_public_rating ON recommendation_movie (rating DESC NULLS LAST, movie_id) WHERE status = 'PUBLISHED';

CREATE TABLE recommendation_review (
    review_id UUID PRIMARY KEY,
    movie_id UUID NOT NULL,
    user_id UUID NOT NULL,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'HIDDEN')),
    source_version BIGINT NOT NULL CHECK (source_version >= 0),
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (movie_id, user_id)
);
CREATE INDEX ix_recommendation_review_public_movie ON recommendation_review (movie_id, rating) WHERE status = 'PUBLISHED';
CREATE INDEX ix_recommendation_review_user ON recommendation_review (user_id, movie_id) WHERE status = 'PUBLISHED';

CREATE TABLE user_movie_signal (
    user_id UUID NOT NULL,
    movie_id UUID NOT NULL,
    signal_type VARCHAR(16) NOT NULL CHECK (signal_type IN ('VIEW', 'FAVORITE', 'DISMISS')),
    weight NUMERIC(6,2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, movie_id, signal_type)
);
CREATE INDEX ix_user_movie_signal_active ON user_movie_signal (user_id, movie_id) WHERE active;

CREATE TABLE recommendation_interaction (
    interaction_id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    movie_id UUID NOT NULL,
    signal_type VARCHAR(16) NOT NULL CHECK (signal_type IN ('VIEW', 'FAVORITE', 'DISMISS')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_recommendation_interaction_key UNIQUE (user_id, idempotency_key)
);
CREATE INDEX ix_recommendation_interaction_user_recent ON recommendation_interaction (user_id, created_at DESC);
