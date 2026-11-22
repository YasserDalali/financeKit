package com.finrisk.app.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;

/** Portable INSERT that returns the generated id (H2 has no RETURNING). */
public final class Sql {
    private Sql() {}

    public static long insert(JdbcClient db, String sql, Object... params) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        db.sql(sql).params(params).update(keys, "id");
        return keys.getKey().longValue();
    }
}
