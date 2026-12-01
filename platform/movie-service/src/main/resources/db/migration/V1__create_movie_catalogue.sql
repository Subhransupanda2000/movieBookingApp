CREATE TABLE movie (
    movie_id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    language VARCHAR(60) NOT NULL,
    genre VARCHAR(40) NOT NULL,
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes BETWEEN 1 AND 600),
    rating NUMERIC(3,1) CHECK (rating BETWEEN 0 AND 10),
    release_date DATE,
    poster_url VARCHAR(500),
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_movie_status_title ON movie (status, lower(title));
CREATE INDEX ix_movie_genre_language ON movie (genre, language) WHERE status = 'PUBLISHED';

INSERT INTO movie (movie_id, title, description, language, genre, duration_minutes, rating, release_date, poster_url, status) VALUES
('10000000-0000-0000-0000-000000000001', 'Dune: Part Two', 'Paul Atreides unites with Chani and the Fremen while seeking revenge against the conspirators who destroyed his family.', 'English', 'Sci-fi', 166, 8.7, '2024-03-01', 'https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg', 'PUBLISHED'),
('10000000-0000-0000-0000-000000000002', 'Inside Out 2', 'Riley enters adolescence as new emotions arrive at headquarters.', 'English', 'Animation', 96, 7.8, '2024-06-14', 'https://image.tmdb.org/t/p/w500/vpnVM9B6NMmQpWeZvzLvDESb2QY.jpg', 'PUBLISHED'),
('10000000-0000-0000-0000-000000000003', 'Deadpool & Wolverine', 'Wade Wilson is pulled into a mission that brings him together with Wolverine.', 'English', 'Action', 127, 8.1, '2024-07-26', 'https://image.tmdb.org/t/p/w500/8cdWjvZQUExUUTzyp4t6EDMubfO.jpg', 'PUBLISHED'),
('10000000-0000-0000-0000-000000000004', 'Oppenheimer', 'The story of J. Robert Oppenheimer and the development of the atomic bomb.', 'English', 'Drama', 180, 8.9, '2023-07-21', 'https://image.tmdb.org/t/p/w500/ptpr0kGAckfQkJeJIt8st5dglvd.jpg', 'PUBLISHED');
