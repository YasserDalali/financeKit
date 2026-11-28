package com.finrisk.app.web;

import com.finrisk.api.model.HealthResponse;
import com.finrisk.api.web.HealthApi;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController implements HealthApi {
    private final JdbcClient db;

    public HealthController(JdbcClient db) { this.db = db; }

    @Override
    public ResponseEntity<HealthResponse> getHealth() {
        String database;
        try {
            db.sql("SELECT 1").query(Integer.class).single();
            database = "UP";
        } catch (RuntimeException e) {
            database = "DOWN";
        }
        return ResponseEntity.ok(new HealthResponse().status("UP").database(database));
    }
}
