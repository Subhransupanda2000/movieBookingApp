package com.screenhouse.user.profile;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class UserProfileConsumerTest {
    @Test
    void registrationEventCreatesProfileWithoutOverwritingAnExistingUserEdit() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        String event = """
                {"eventType":"user.registered","data":{"userId":"%s","name":"Alex","phone":"+14155550123"}}
                """.formatted(userId);

        new UserProfileConsumer(jdbc, new ObjectMapper()).consume(event);

        verify(jdbc).update(contains("ON CONFLICT (user_id) DO NOTHING"), eq(userId), eq("Alex"), eq("+14155550123"));
    }

    @Test
    void unknownEventIsRejectedBeforeWrite() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UserProfileConsumer consumer = new UserProfileConsumer(jdbc, new ObjectMapper());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> consumer.consume("{\"eventType\":\"unexpected\"}"));
        verifyNoInteractions(jdbc);
    }
}
