package com.screenhouse.movie.catalogue;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.UUID;

@RestController
public class MovieAdminController {
    private final MovieAdminService service;
    private final byte[] serviceToken;

    public MovieAdminController(MovieAdminService service, @Value("${movie.admin-token}") String configuredToken) {
        if (configuredToken == null || configuredToken.length() < 32)
            throw new IllegalStateException("MOVIE_ADMIN_TOKEN must be at least 32 characters");
        this.service = service;
        this.serviceToken = configuredToken.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    @PostMapping("/internal/movies")
    ResponseEntity<Movie> create(@RequestHeader("X-Service-Token") String token, @Valid @RequestBody MovieRequest request) {
        authorize(token);
        Movie movie = service.create(request.movieId(), request.metadata());
        return ResponseEntity.status(HttpStatus.CREATED).body(movie);
    }

    @PutMapping("/internal/movies/{movieId}")
    Movie update(@RequestHeader("X-Service-Token") String token, @PathVariable UUID movieId,
                 @Valid @RequestBody MovieRequest request) {
        authorize(token);
        return service.update(movieId, request.metadata());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<String> staleUpdate() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body("Movie changed concurrently; reload and retry the update");
    }

    private void authorize(String presented) {
        if (presented == null || !MessageDigest.isEqual(serviceToken,
                presented.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid catalogue service credential");
    }

    public record MovieRequest(UUID movieId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 20_000) String description,
            @NotBlank @Size(max = 60) String language,
            @NotBlank @Size(max = 40) String genre,
            @Min(1) @Max(600) int durationMinutes,
            @DecimalMin("0.0") @DecimalMax("10.0") @Digits(integer = 2, fraction = 1) BigDecimal rating,
            LocalDate releaseDate,
            @Size(max = 500) String posterUrl,
            @NotBlank @Size(max = 20) String status) {
        MovieAdminService.MovieMetadata metadata() {
            if (!"DRAFT".equals(status) && !"PUBLISHED".equals(status) && !"ARCHIVED".equals(status))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status must be DRAFT, PUBLISHED, or ARCHIVED");
            return new MovieAdminService.MovieMetadata(title, description, language, genre, durationMinutes,
                    rating, releaseDate, posterUrl, status);
        }
    }
}
