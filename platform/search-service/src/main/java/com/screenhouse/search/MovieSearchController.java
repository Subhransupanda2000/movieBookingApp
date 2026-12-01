package com.screenhouse.search;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/search/movies")
public class MovieSearchController {
    private final MovieSearchService search;
    public MovieSearchController(MovieSearchService search) { this.search = search; }

    @GetMapping
    MovieSearchService.SearchPage search(@RequestParam(required = false) String q,
                                         @RequestParam(required = false) String genre,
                                         @RequestParam(required = false) String language,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative and size must be between 1 and 100");
        q = blank(q);
        genre = blank(genre);
        language = blank(language);
        if (page > 1_000_000 || (q != null && q.length() > 200) || (genre != null && genre.length() > 40) ||
                (language != null && language.length() > 60))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search filters exceed the supported length or page range");
        return search.search(q, genre, language, page, size);
    }

    private static String blank(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
