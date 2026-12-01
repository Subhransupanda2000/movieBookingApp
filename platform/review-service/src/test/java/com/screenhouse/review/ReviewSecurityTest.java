package com.screenhouse.review;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReviewController.class)
@AutoConfigureMockMvc
@Import(SecurityConfiguration.class)
class ReviewSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean ReviewService reviews;

    @Test
    void publishedReviewsArePublicButReviewSubmissionRequiresLogin() throws Exception {
        UUID movieId = UUID.randomUUID();
        when(reviews.published(eq(movieId), eq(0), eq(20)))
                .thenReturn(new ReviewService.ReviewPage(List.of(), 0, 20, 0, 0));
        mvc.perform(get("/api/v1/reviews/movies/{movieId}", movieId)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/reviews").contentType("application/json")
                .content("{\"movieId\":\"" + movieId + "\",\"rating\":5,\"title\":\"Great\",\"body\":\"Loved it\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyAdminCanModerateReviews() throws Exception {
        mvc.perform(get("/api/v1/reviews/moderation/pending")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reviews/moderation/pending")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }
}
