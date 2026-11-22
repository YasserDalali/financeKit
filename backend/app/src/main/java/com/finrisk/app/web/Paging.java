package com.finrisk.app.web;

import java.util.List;
import java.util.Map;

/** Page maths and a whitelisted ORDER BY built from the spec's `sort=field,dir` parameters. */
public record Paging(int page, int size) {

    public int offset() { return page * size; }

    public int totalPages(long total) { return (int) Math.ceil(total / (double) size); }

    public boolean last(long total) { return (long) (page + 1) * size >= total; }

    /** `columns` maps API field names to SQL columns; unknown fields are a 400. */
    public static String orderBy(List<String> sort, Map<String, String> columns, String fallback) {
        if (sort == null || sort.isEmpty() || sort.stream().allMatch(String::isBlank)) return " ORDER BY " + fallback;
        StringBuilder sb = new StringBuilder();
        // Spring splits "a,desc" into ["a","desc"]; rebuild field/direction pairs.
        for (int i = 0; i < sort.size(); i++) {
            String field = sort.get(i).trim();
            if (field.isEmpty()) continue;
            String dir = "ASC";
            if (i + 1 < sort.size() && sort.get(i + 1).trim().matches("(?i)asc|desc")) dir = sort.get(++i).trim().toUpperCase();
            String column = columns.get(field);
            if (column == null) throw ApiException.invalid("Unknown sort field " + field);
            sb.append(sb.isEmpty() ? " ORDER BY " : ", ").append(column).append(' ').append(dir);
        }
        return sb.append(", ").append(fallback).toString();
    }
}
