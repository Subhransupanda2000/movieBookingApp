package com.screenhouse.movie.catalogue;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/movies")
public class MovieController {
    private final MovieRepository movies;
    public MovieController(MovieRepository movies) { this.movies = movies; }

    @GetMapping
    MoviePage list(@RequestParam(required = false) String q,
                   @RequestParam(required = false) String genre,
                   @RequestParam(required = false) String language,
                   @RequestParam(defaultValue = "0") int page,
                   @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative and size must be between 1 and 100");
        Page<Movie> result = movies.search(blankToNull(q), blankToNull(genre), blankToNull(language),
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "title")));
        return new MoviePage(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/{movieId}")
    Movie get(@PathVariable UUID movieId) {
        return movies.findById(movieId).filter(movie -> "PUBLISHED".equals(movie.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Movie not found"));
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    public record MoviePage(java.util.List<Movie> items, int page, int size, long totalElements, int totalPages) { }
}
