CREATE TABLE search_movie (
    movie_id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    language VARCHAR(60) NOT NULL,
    genre VARCHAR(40) NOT NULL,
    duration_minutes INTEGER NOT NULL,
    rating NUMERIC(3,1),
    release_date DATE,
    poster_url VARCHAR(500),
    status VARCHAR(20) NOT NULL,
    source_version BIGINT NOT NULL,
    source_updated_at TIMESTAMPTZ NOT NULL,
    search_vector TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('simple', coalesce(title,'') || ' ' || coalesce(description,'') || ' ' || coalesce(genre,''))
    ) STORED
);
CREATE INDEX ix_search_movie_vector ON search_movie USING GIN (search_vector);
CREATE INDEX ix_search_movie_genre_language ON search_movie (lower(genre), lower(language), title) WHERE status = 'PUBLISHED';
CREATE INDEX ix_search_movie_status_updated ON search_movie (status, source_updated_at DESC);
