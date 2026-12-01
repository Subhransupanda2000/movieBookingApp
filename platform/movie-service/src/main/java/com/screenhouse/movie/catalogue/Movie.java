package com.screenhouse.movie.catalogue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "movie")
public class Movie {
    @Id
    private UUID movieId;
    @Column(nullable = false, length = 200)
    private String title;
    @Column(nullable = false, columnDefinition = "text")
    private String description;
    @Column(nullable = false, length = 60)
    private String language;
    @Column(nullable = false, length = 40)
    private String genre;
    @Column(nullable = false)
    private int durationMinutes;
    @Column(precision = 3, scale = 1)
    private BigDecimal rating;
    private LocalDate releaseDate;
    @Column(length = 500)
    private String posterUrl;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    @Version
    private long version;

    protected Movie() { }

    public Movie(UUID movieId, String title, String description, String language, String genre,
                 int durationMinutes, BigDecimal rating, LocalDate releaseDate, String posterUrl, String status) {
        this.movieId = movieId == null ? UUID.randomUUID() : movieId;
        this.title = title;
        this.description = description;
        this.language = language;
        this.genre = genre;
        this.durationMinutes = durationMinutes;
        this.rating = rating;
        this.releaseDate = releaseDate;
        this.posterUrl = posterUrl;
        this.status = status;
    }

    public void update(String title, String description, String language, String genre, int durationMinutes,
                       BigDecimal rating, LocalDate releaseDate, String posterUrl, String status) {
        this.title = title;
        this.description = description;
        this.language = language;
        this.genre = genre;
        this.durationMinutes = durationMinutes;
        this.rating = rating;
        this.releaseDate = releaseDate;
        this.posterUrl = posterUrl;
        this.status = status;
    }

    @PrePersist
    void created() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate
    void updated() { updatedAt = Instant.now(); }

    public UUID getMovieId() { return movieId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getLanguage() { return language; }
    public String getGenre() { return genre; }
    public int getDurationMinutes() { return durationMinutes; }
    public BigDecimal getRating() { return rating; }
    public LocalDate getReleaseDate() { return releaseDate; }
    public String getPosterUrl() { return posterUrl; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
