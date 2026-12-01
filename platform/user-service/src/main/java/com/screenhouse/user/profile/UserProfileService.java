package com.screenhouse.user.profile;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Service
public class UserProfileService {
    private final JdbcTemplate jdbc;
    public UserProfileService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public Profile getOrProvision(UUID userId, String email, String tokenName, String tokenPhone) {
        ensureProfile(userId, tokenName, tokenPhone);
        return load(userId, email);
    }

    @Transactional
    public Profile update(UUID userId, String email, String tokenName, String tokenPhone,
                          String name, String phone, long expectedVersion) {
        ensureProfile(userId, tokenName, tokenPhone);
        int updated = jdbc.update("""
                UPDATE user_profile SET name=?,phone=?,version=version+1,updated_at=now()
                WHERE user_id=? AND version=?
                """, name.trim(), phone, userId, expectedVersion);
        if (updated != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Profile version is stale; reload and retry");
        return load(userId, email);
    }

    private void ensureProfile(UUID userId, String name, String phone) {
        String safeName = name == null || name.isBlank() ? "User" : name.trim();
        jdbc.update("""
                INSERT INTO user_profile(user_id,name,phone,version,created_at,updated_at)
                VALUES (?,?,?,0,now(),now()) ON CONFLICT (user_id) DO NOTHING
                """, userId, safeName, phone);
    }

    private Profile load(UUID userId, String email) {
        return jdbc.query("SELECT user_id,name,phone,version,created_at,updated_at FROM user_profile WHERE user_id=?",
                rs -> rs.next() ? new Profile(UUID.fromString(rs.getString("user_id")), email, rs.getString("name"),
                        rs.getString("phone"), rs.getLong("version"), rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()) : null, userId);
    }

    public record Profile(UUID userId, String email, String name, String phone, long version,
                          Instant createdAt, Instant updatedAt) { }
}
