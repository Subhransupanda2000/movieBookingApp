package com.screenhouse.review;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {
    private final ReviewService reviews;
    public ReviewController(ReviewService reviews) { this.reviews = reviews; }

    @PostMapping
    ResponseEntity<ReviewService.ReviewItem> create(JwtAuthenticationToken user, @Valid @RequestBody CreateReview request) {
        ReviewService.CreateResult result = reviews.create(userId(user), request.movieId(), request.rating(), request.title(), request.body());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.review());
    }

    @PutMapping("/{reviewId}")
    ReviewService.ReviewItem update(JwtAuthenticationToken user, @PathVariable UUID reviewId,
                                    @Valid @RequestBody UpdateReview request) {
        return reviews.update(userId(user), reviewId, request.rating(), request.title(), request.body(), request.expectedVersion());
    }

    @PutMapping("/{reviewId}/moderation")
    ReviewService.ReviewItem moderate(JwtAuthenticationToken user, @PathVariable UUID reviewId,
                                      @Valid @RequestBody Moderation request) {
        return reviews.moderate(userId(user), reviewId, request.status(), request.expectedVersion(), request.note());
    }

    @GetMapping("/moderation/pending")
    ReviewService.ReviewPage pending(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "50") int size) {
        validatePage(page, size);
        return reviews.pending(page, size);
    }

    @GetMapping("/movies/{movieId}")
    ReviewService.ReviewPage published(@PathVariable UUID movieId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        validatePage(page, size);
        return reviews.published(movieId, page, size);
    }

    @GetMapping("/movies/{movieId}/summary")
    ReviewService.RatingSummary summary(@PathVariable UUID movieId) { return reviews.summary(movieId); }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1_000_000 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page and size are outside supported bounds");
    }

    private static UUID userId(JwtAuthenticationToken authentication) {
        try { return UUID.fromString(authentication.getToken().getSubject()); }
        catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user subject"); }
    }

    public record CreateReview(@NotNull UUID movieId, @Min(1) @Max(5) int rating,
                               @NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 5000) String body) { }
    public record UpdateReview(@Min(1) @Max(5) int rating, @NotBlank @Size(max = 120) String title,
                               @NotBlank @Size(max = 5000) String body, @NotNull @Min(0) Long expectedVersion) { }
    public record Moderation(@NotBlank @Pattern(regexp = "PUBLISHED|HIDDEN") String status,
                             @NotNull @Min(0) Long expectedVersion, @Size(max = 1000) String note) { }
}
