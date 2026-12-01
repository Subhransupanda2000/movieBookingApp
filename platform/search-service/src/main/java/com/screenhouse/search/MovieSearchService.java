package com.screenhouse.search;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class MovieSearchService {
    private final JdbcTemplate jdbc;
    public MovieSearchService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public SearchPage search(String query, String genre, String language, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE status='PUBLISHED'");
        List<Object> parameters = new ArrayList<>();
        if (query != null) { where.append(" AND search_vector @@ plainto_tsquery('simple', ?)"); parameters.add(query); }
        if (genre != null) { where.append(" AND lower(genre)=lower(?)"); parameters.add(genre); }
        if (language != null) { where.append(" AND lower(language)=lower(?)"); parameters.add(language); }
        Long total = jdbc.queryForObject("SELECT count(*) FROM search_movie" + where, Long.class, parameters.toArray());
        String order = query == null ? " ORDER BY title" : " ORDER BY ts_rank(search_vector, plainto_tsquery('simple', ?)) DESC, title";
        List<Object> selectParameters = new ArrayList<>(parameters);
        if (query != null) selectParameters.add(query);
        selectParameters.add(size);
        selectParameters.add(page * size);
        List<MovieHit> items = jdbc.query("""
                SELECT movie_id,title,description,language,genre,duration_minutes,rating,release_date,poster_url
                FROM search_movie
                """ + where + order + " LIMIT ? OFFSET ?", (rs, row) -> new MovieHit(
                UUID.fromString(rs.getString("movie_id")), rs.getString("title"), rs.getString("description"),
                rs.getString("language"), rs.getString("genre"), rs.getInt("duration_minutes"),
                rs.getBigDecimal("rating"), rs.getObject("release_date", LocalDate.class), rs.getString("poster_url")), selectParameters.toArray());
        long count = total == null ? 0 : total;
        return new SearchPage(items, page, size, count, (int) Math.ceil((double) count / size));
    }

    public record MovieHit(UUID movieId, String title, String description, String language, String genre,
                           int durationMinutes, BigDecimal rating, LocalDate releaseDate, String posterUrl) { }
    public record SearchPage(List<MovieHit> items, int page, int size, long totalElements, int totalPages) { }
}
