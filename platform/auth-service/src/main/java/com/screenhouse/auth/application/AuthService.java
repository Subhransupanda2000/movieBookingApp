package com.screenhouse.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;

import com.screenhouse.auth.account.RefreshToken;
import com.screenhouse.auth.account.RefreshTokenRepository;
import com.screenhouse.auth.account.UserAccount;
import com.screenhouse.auth.account.UserAccountRepository;
import com.screenhouse.shared.eventing.OutboxStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserAccountRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwtEncoder;
    private final OutboxStore outbox;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public AuthService(UserAccountRepository users, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwords, JwtEncoder jwtEncoder, OutboxStore outbox,
                       @Value("${security.jwt.access-ttl:PT15M}") Duration accessTtl,
                       @Value("${security.jwt.refresh-ttl:P30D}") Duration refreshTtl) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwords = passwords;
        this.jwtEncoder = jwtEncoder;
        this.outbox = outbox;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    @Transactional
    public AuthTokens register(String name, String email, String phone, String password) {
        String normalizedEmail = normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        UserAccount user = users.saveAndFlush(new UserAccount(name.trim(), normalizedEmail, phone, passwords.encode(password)));
        Map<String, Object> userData = new LinkedHashMap<>();
        userData.put("userId", user.getUserId());
        userData.put("name", user.getName());
        userData.put("phone", user.getPhone());
        outbox.append("user-registered", user.getUserId().toString(), "user.registered", user.getUserId().toString(), userData);
        return issueTokens(user);
    }

    @Transactional
    public AuthTokens login(String email, String password) {
        UserAccount user = users.findByEmail(normalizeEmail(email))
                .filter(account -> passwords.matches(password, account.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect"));
        return issueTokens(user);
    }

    @Transactional
    public AuthTokens refresh(String rawToken) {
        Instant now = Instant.now();
        RefreshToken existing = refreshTokens.findForUpdateByTokenHash(hash(rawToken))
                .filter(token -> token.isUsableAt(now))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired"));
        existing.revoke(now);
        return issueTokens(existing.getUser());
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findForUpdateByTokenHash(hash(rawToken)).ifPresent(token -> token.revoke(Instant.now()));
    }

    private AuthTokens issueTokens(UserAccount user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(accessTtl);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().issuer("screenhouse-auth").issuedAt(now).expiresAt(expiresAt)
                .subject(user.getUserId().toString()).claim("email", user.getEmail())
                .claim("name", user.getName()).claim("roles", List.of("ROLE_" + user.getRole().name()));
        if (user.getPhone() != null) claims.claim("phone", user.getPhone());
        String access = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(user, hash(refresh), now.plus(refreshTtl)));
        return new AuthTokens(access, refresh, "Bearer", accessTtl.toSeconds());
    }

    private static String normalizeEmail(String email) { return email.trim().toLowerCase(Locale.ROOT); }

    private static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
