package com.finrisk.app.identity;

import com.finrisk.api.model.LoginRequest;
import com.finrisk.api.model.MeResponse;
import com.finrisk.api.model.RegisterRequest;
import com.finrisk.api.model.TokenResponse;
import com.finrisk.api.web.AuthApi;
import com.finrisk.app.security.CurrentUser;
import com.finrisk.app.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;

@RestController
public class AuthController implements AuthApi {
    private static final Duration TOKEN_LIFE = Duration.ofHours(12);

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final String adminEmail;

    public AuthController(JdbcClient db, PasswordEncoder passwords, JwtEncoder jwt, @Value("${finrisk.admin-email:}") String adminEmail) {
        this.db = db;
        this.passwords = passwords;
        this.jwt = jwt;
        this.adminEmail = adminEmail.toLowerCase(Locale.ROOT);
    }

    record User(long id, String email, String passwordHash, String displayName, String role) {}

    @Override
    public ResponseEntity<TokenResponse> register(RegisterRequest req) {
        String email = req.getEmail().trim().toLowerCase(Locale.ROOT);
        if (find(email) != null) throw ApiException.conflict("Email already registered");
        String role = !adminEmail.isEmpty() && adminEmail.equals(email) ? "ADMIN" : "USER";
        db.sql("INSERT INTO users(email, password_hash, display_name, role) VALUES (?,?,?,?)")
                .params(email, passwords.encode(req.getPassword()), req.getDisplayName().trim(), role).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(token(find(email)));
    }

    @Override
    public ResponseEntity<TokenResponse> login(LoginRequest req) {
        User u = find(req.getEmail().trim().toLowerCase(Locale.ROOT));
        if (u == null || !passwords.matches(req.getPassword(), u.passwordHash()))
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Wrong email or password");
        return ResponseEntity.ok(token(u));
    }

    @Override
    public ResponseEntity<MeResponse> getMe() {
        User u = db.sql("SELECT id, email, password_hash, display_name, role FROM users WHERE id = ?")
                .param(CurrentUser.id()).query(User.class).optional().orElseThrow(() -> ApiException.notFound("User"));
        return ResponseEntity.ok(me(u));
    }

    private User find(String email) {
        return db.sql("SELECT id, email, password_hash, display_name, role FROM users WHERE email = ?")
                .param(email).query(User.class).optional().orElse(null);
    }

    private TokenResponse token(User u) {
        Instant now = Instant.now(), exp = now.plus(TOKEN_LIFE);
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(String.valueOf(u.id())).issuedAt(now).expiresAt(exp)
                .claim("email", u.email()).claim("role", u.role()).build();
        String value = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new TokenResponse().token(value).expiresAt(exp.atOffset(ZoneOffset.UTC)).user(me(u));
    }

    private static MeResponse me(User u) {
        return new MeResponse().id(u.id()).email(u.email()).displayName(u.displayName()).role(MeResponse.RoleEnum.fromValue(u.role()));
    }
}
