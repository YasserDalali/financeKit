package com.finrisk.marketdata.sources;

import com.finrisk.marketdata.PriceData.Close;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** US Treasury daily par yield curve CSV (public, no key). Yields are converted from percent to decimals. */
public final class TreasurySource {
    public static final String NAME = "treasury";
    private static final String URL = "https://home.treasury.gov/resource-center/data-chart-center/interest-rates/daily-treasury-rates.csv/%d/all?type=daily_treasury_yield_curve&field_tdr_date_value=%d&page&_format=csv";
    private static final DateTimeFormatter US = DateTimeFormatter.ofPattern("MM/dd/yyyy");
    private static final Map<String, String> COLUMNS = Map.of("M3", "3 Mo", "Y2", "2 Yr", "Y10", "10 Yr");
    private final Http http;

    public TreasurySource(Http http) { this.http = http; }

    /** One request per calendar year from fromYear to the current year. */
    public Optional<List<Close>> yields(String tenor, int fromYear, int toYear) {
        String column = COLUMNS.get(tenor);
        if (column == null) return Optional.empty();
        TreeMap<LocalDate, Double> points = new TreeMap<>();
        for (int y = fromYear; y <= toYear; y++) {
            String csv = http.text(NAME, String.format(URL, y, y), Map.of());
            if (csv == null || csv.isBlank()) continue;
            String[] lines = csv.split("\r?\n");
            List<String> header = Arrays.stream(lines[0].split(",")).map(s -> s.replace("\"", "").trim()).toList();
            int idx = header.indexOf(column);
            if (idx < 0) continue;
            for (int i = 1; i < lines.length; i++) {
                String[] cells = lines[i].split(",");
                if (cells.length <= idx || cells[idx].isBlank()) continue;
                points.put(LocalDate.parse(cells[0].replace("\"", ""), US), Double.parseDouble(cells[idx]) / 100);
            }
        }
        List<Close> out = new ArrayList<>();
        points.forEach((d, v) -> out.add(new Close(d, v)));
        return Optional.of(out);
    }
}
