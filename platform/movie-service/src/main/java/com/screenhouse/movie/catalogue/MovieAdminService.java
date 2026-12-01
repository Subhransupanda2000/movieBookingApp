package com.screenhouse.movie.catalogue;

import com.screenhouse.shared.eventing.OutboxStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class MovieAdminService {
    private final MovieRepository movies;
    private final OutboxStore outbox;

    public MovieAdminService(MovieRepository movies, OutboxStore outbox) { this.movies = movies; this.outbox = outbox; }

    @Transactional
    public Movie create(UUID movieId, MovieMetadata metadata) {
        if (movieId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "movieId is required for retry-safe creation");
        if (movies.existsById(movieId)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Movie already exists");
        Movie movie = movies.saveAndFlush(new Movie(movieId, metadata.title(), metadata.description(), metadata.language(),
                metadata.genre(), metadata.durationMinutes(), metadata.rating(), metadata.releaseDate(), metadata.posterUrl(), metadata.status()));
        publish(movie);
        return movie;
    }

    @Transactional
    public Movie update(UUID movieId, MovieMetadata metadata) {
        Movie movie = movies.findById(movieId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Movie not found"));
        movie.update(metadata.title(), metadata.description(), metadata.language(), metadata.genre(), metadata.durationMinutes(),
                metadata.rating(), metadata.releaseDate(), metadata.posterUrl(), metadata.status());
        movie = movies.saveAndFlush(movie);
        publish(movie);
        return movie;
    }

    private void publish(Movie movie) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("movieId", movie.getMovieId());
        data.put("title", movie.getTitle());
        data.put("description", movie.getDescription());
        data.put("language", movie.getLanguage());
        data.put("genre", movie.getGenre());
        data.put("durationMinutes", movie.getDurationMinutes());
        data.put("rating", movie.getRating());
        data.put("releaseDate", movie.getReleaseDate());
        data.put("posterUrl", movie.getPosterUrl());
        data.put("status", movie.getStatus());
        data.put("version", movie.getVersion());
        data.put("updatedAt", movie.getUpdatedAt());
        outbox.append("movie-catalogue-updated", movie.getMovieId().toString(), "movie.catalogue_changed",
                movie.getMovieId().toString(), data);
    }

    public record MovieMetadata(String title, String description, String language, String genre, int durationMinutes,
                                java.math.BigDecimal rating, java.time.LocalDate releaseDate, String posterUrl, String status) { }
}
