package com.screenhouse.recommendation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/recommendations")
public class RecommendationController {
    private final RecommendationService recommendations;

    public RecommendationController(RecommendationService recommendations) { this.recommendations = recommendations; }

    @GetMapping("/trending")
    RecommendationService.RecommendationPage trending(@RequestParam(defaultValue = "20") int limit) {
        return recommendations.trending(limit);
    }

    @GetMapping("/me")
    RecommendationService.RecommendationPage personalized(JwtAuthenticationToken user,
                                                            @RequestParam(defaultValue = "20") int limit) {
        return recommendations.personalized(userId(user), limit);
    }

    @PostMapping("/interactions")
    RecommendationService.InteractionResult record(JwtAuthenticationToken user,
                                                     @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                     @Valid @RequestBody SignalRequest request) {
        return recommendations.record(userId(user), idempotencyKey, request.movieId(), request.signalType());
    }

    private static UUID userId(JwtAuthenticationToken authentication) {
        try { return UUID.fromString(authentication.getToken().getSubject()); }
        catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user subject"); }
    }

    public record SignalRequest(@NotNull UUID movieId, @NotNull RecommendationService.SignalType signalType) { }
}
