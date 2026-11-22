package com.finrisk.app.security;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** The authenticated caller. Ownership always comes from the token, never from paths or bodies. */
public final class CurrentUser {
    private CurrentUser() {}

    public static long id() {
        Jwt jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return Long.parseLong(jwt.getSubject());
    }
}
