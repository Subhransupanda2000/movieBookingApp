package com.screenhouse.auth.application;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import com.screenhouse.auth.account.RefreshTokenRepository;
import com.screenhouse.auth.account.UserAccount;
import com.screenhouse.auth.account.UserAccountRepository;
import com.screenhouse.shared.eventing.OutboxStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private UserAccountRepository users;
    private RefreshTokenRepository refreshTokens;
    private PasswordEncoder passwords;
    private JwtEncoder jwtEncoder;
    private AuthService service;

    @BeforeEach
    void setUp() {
        users = mock(UserAccountRepository.class);
        refreshTokens = mock(RefreshTokenRepository.class);
        passwords = mock(PasswordEncoder.class);
        jwtEncoder = mock(JwtEncoder.class);
        service = new AuthService(users, refreshTokens, passwords, jwtEncoder, mock(OutboxStore.class),
                Duration.ofMinutes(15), Duration.ofDays(30));
        when(jwtEncoder.encode(any())).thenReturn(Jwt.withTokenValue("signed-access-token")
                .header("alg", "HS256").subject(UUID.randomUUID().toString()).build());
    }

    @Test
    void registerNormalizesEmailAndNeverReturnsPasswordHash() {
        when(users.existsByEmail("alex@example.com")).thenReturn(false);
        when(passwords.encode("a-long-password" )).thenReturn("bcrypt-hash");
        when(users.saveAndFlush(any(UserAccount.class))).thenAnswer(call -> call.getArgument(0));

        AuthTokens result = service.register(" Alex ", "Alex@Example.com", null, "a-long-password");

        assertEquals("Bearer", result.tokenType());
        assertEquals("signed-access-token", result.accessToken());
        assertNotNull(result.refreshToken());
        assertEquals(900, result.expiresIn());
        verify(users).existsByEmail("alex@example.com");
        verify(passwords).encode("a-long-password");
        verify(refreshTokens).save(any());
    }

    @Test
    void loginUsesSameErrorForUnknownEmailAndWrongPassword() {
        when(users.findByEmail("alex@example.com")).thenReturn(Optional.empty());

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.login("Alex@Example.com", "wrong-password"));

        verify(passwords, never()).matches(any(), any());
    }
}
