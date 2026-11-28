package com.finrisk.app.securities;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** The symbols stored ahead of time (resources/seed-universe.txt). Value = true for funds (marked with *). */
public final class SeedUniverse {
    private SeedUniverse() {}

    public static Map<String, Boolean> load() {
        try (InputStream in = SeedUniverse.class.getResourceAsStream("/seed-universe.txt")) {
            Map<String, Boolean> out = new LinkedHashMap<>();
            Arrays.stream(new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")).filter(l -> !l.startsWith("#"))
                    .flatMap(l -> Arrays.stream(l.trim().split("\\s+"))).filter(s -> s.matches("[A-Z.]+\\*?"))
                    .forEach(s -> out.put(s.replace("*", ""), s.endsWith("*")));
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
