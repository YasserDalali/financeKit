package com.finrisk.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.finrisk")
public class FinRiskApplication {
    public static void main(String[] args) {
        databaseUrl(System.getenv("DATABASE_URL"));
        SpringApplication.run(FinRiskApplication.class, args);
    }

    /** Prisma Postgres and Render give postgres://user:pass@host:port/db?params; JDBC needs it split. */
    static void databaseUrl(String url) {
        if (url == null || url.isBlank() || url.startsWith("jdbc:")) return;
        java.net.URI u = java.net.URI.create(url.replaceFirst("^postgres(ql)?://", "http://"));
        String[] userInfo = u.getRawUserInfo() == null ? new String[0] : u.getRawUserInfo().split(":", 2);
        System.setProperty("spring.datasource.url", "jdbc:postgresql://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "") + u.getRawPath()
                + (u.getRawQuery() == null ? "?sslmode=require" : "?" + u.getRawQuery()));
        if (userInfo.length > 0) System.setProperty("spring.datasource.username", java.net.URLDecoder.decode(userInfo[0], java.nio.charset.StandardCharsets.UTF_8));
        if (userInfo.length > 1) System.setProperty("spring.datasource.password", java.net.URLDecoder.decode(userInfo[1], java.nio.charset.StandardCharsets.UTF_8));
    }
}
