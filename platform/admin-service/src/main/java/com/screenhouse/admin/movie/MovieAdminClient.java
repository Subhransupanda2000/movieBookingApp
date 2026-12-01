package com.screenhouse.admin.movie;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

@Component
public class MovieAdminClient {
    private final RestClient client;

    public MovieAdminClient(RestClient.Builder builder,
                            @Value("${services.movie.url}") String baseUrl,
                            @Value("${services.movie.token}") String token) {
        if (token == null || token.length() < 32) throw new IllegalStateException("MOVIE_ADMIN_TOKEN must be at least 32 characters");
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(4));
        this.client = builder.requestFactory(requestFactory).baseUrl(baseUrl)
                .defaultHeader("X-Service-Token", token).build();
    }

    public MovieResponse create(MovieRequest request) {
        try {
            return client.post().uri("/internal/movies").body(request).retrieve().body(MovieResponse.class);
        } catch (RestClientResponseException error) {
            throw mapResponse(error);
        } catch (ResourceAccessException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Movie service is unavailable");
        }
    }

    public MovieResponse update(UUID movieId, MovieRequest request) {
        try {
            return client.put().uri("/internal/movies/{movieId}", movieId).body(request).retrieve().body(MovieResponse.class);
        } catch (RestClientResponseException error) {
            throw mapResponse(error);
        } catch (ResourceAccessException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Movie service is unavailable");
        }
    }

    private static ResponseStatusException mapResponse(RestClientResponseException error) {
        HttpStatus status = HttpStatus.resolve(error.getStatusCode().value());
        if (status == null || status.is5xxServerError())
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Movie service could not complete the catalogue request");
        if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN)
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Movie service rejected the admin-service credential");
        return new ResponseStatusException(status, "Movie service rejected the catalogue request");
    }

    public record MovieRequest(UUID movieId, String title, String description, String language, String genre,
                               int durationMinutes, BigDecimal rating, LocalDate releaseDate, String posterUrl,
                               String status) { }
    public record MovieResponse(UUID movieId, String title, String description, String language, String genre,
                                int durationMinutes, BigDecimal rating, LocalDate releaseDate, String posterUrl,
                                String status, long version) { }
}
