package com.screenhouse.admin.movie;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/movies")
public class AdminMovieController {
    private final MovieAdminClient movies;
    public AdminMovieController(MovieAdminClient movies) { this.movies = movies; }

    @PostMapping
    ResponseEntity<MovieAdminClient.MovieResponse> create(@Valid @RequestBody MovieMutation request) {
        if (request.movieId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "movieId is required for creation");
        return ResponseEntity.status(HttpStatus.CREATED).body(movies.create(request.toClientRequest()));
    }

    @PutMapping("/{movieId}")
    MovieAdminClient.MovieResponse update(@PathVariable UUID movieId, @Valid @RequestBody MovieMutation request) {
        if (request.movieId() != null && !request.movieId().equals(movieId))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "movieId in the request must match the path");
        return movies.update(movieId, request.toClientRequest());
    }

    public record MovieMutation(
            UUID movieId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 20_000) String description,
            @NotBlank @Size(max = 60) String language,
            @NotBlank @Size(max = 40) String genre,
            @Min(1) @Max(600) int durationMinutes,
            @DecimalMin("0.0") @DecimalMax("10.0") @Digits(integer = 2, fraction = 1) BigDecimal rating,
            LocalDate releaseDate,
            @Size(max = 500) String posterUrl,
            @NotBlank @Pattern(regexp = "DRAFT|PUBLISHED|ARCHIVED") String status) {
        MovieAdminClient.MovieRequest toClientRequest() {
            return new MovieAdminClient.MovieRequest(movieId, title, description, language, genre, durationMinutes,
                    rating, releaseDate, posterUrl, status);
        }
    }
}
