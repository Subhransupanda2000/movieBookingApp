package com.screenhouse.admin.movie;

import com.screenhouse.admin.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminMovieController.class)
@AutoConfigureMockMvc
@Import(SecurityConfiguration.class)
class AdminMovieSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean MovieAdminClient movies;

    @Test
    void unauthenticatedAndCustomerRequestsCannotWriteCatalogue() throws Exception {
        String body = """
                {"movieId":"10000000-0000-0000-0000-000000000005","title":"Example","description":"A film",
                 "language":"English","genre":"Drama","durationMinutes":120,"rating":8.0,"releaseDate":"2026-01-01","status":"DRAFT"}
                """;
        mvc.perform(post("/api/v1/admin/movies").contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/movies").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType("application/json").content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminRoleCanCreateMovie() throws Exception {
        UUID movieId = UUID.fromString("10000000-0000-0000-0000-000000000005");
        String body = """
                {"movieId":"%s","title":"Example","description":"A film","language":"English",
                 "genre":"Drama","durationMinutes":120,"rating":8.0,"releaseDate":"2026-01-01","status":"DRAFT"}
                """.formatted(movieId);
        when(movies.create(any())).thenReturn(new MovieAdminClient.MovieResponse(movieId, "Example", "A film", "English",
                "Drama", 120, new BigDecimal("8.0"), LocalDate.of(2026, 1, 1), null, "DRAFT", 0));

        mvc.perform(post("/api/v1/admin/movies").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated());

        verify(movies).create(any());
    }
}
