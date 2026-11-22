package com.finrisk.app.security;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The authenticated caller. Ownership always comes from the token, never from paths or bodies.
 * Local tokens carry the numeric user id as `sub`. Clerk tokens carry `user_...`: that user is created on first sight.
 */
@Component
public class CurrentUser {
    private static CurrentUser instance;
    private final JdbcClient db;
    private final Map<String, Long> clerkIds = new ConcurrentHashMap<>();

    public CurrentUser(JdbcClient db) {
        this.db = db;
        instance = this;
    }

    public static long id() { return instance.resolve(); }

    private long resolve() {
        Jwt jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        String sub = jwt.getSubject();
        if (sub.chars().allMatch(Character::isDigit)) return Long.parseLong(sub);
        return clerkIds.computeIfAbsent(sub, s -> db.sql("SELECT id FROM users WHERE external_id = ?").param(s).query(Long.class).optional().orElseGet(() -> {
            String email = jwt.getClaimAsString("email");
            com.finrisk.app.web.Sql.insert(db, "INSERT INTO users(email, display_name, role, external_id) VALUES (?,?,?,?)",
                    email == null ? s + "@clerk.local" : email, jwt.getClaimAsString("name") == null ? "Investor" : jwt.getClaimAsString("name"), "USER", s);
            return db.sql("SELECT id FROM users WHERE external_id = ?").param(s).query(Long.class).single();
        }));
    }
}
