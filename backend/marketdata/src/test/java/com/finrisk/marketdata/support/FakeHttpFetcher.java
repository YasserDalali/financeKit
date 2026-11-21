package com.finrisk.marketdata.support;

import com.finrisk.marketdata.source.HttpFetcher;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scripted HTTP. A route matches when the URL contains its text. Several routes with the same text answer in order. */
public final class FakeHttpFetcher implements HttpFetcher {

    private record Route(String contains, int status, String body, IOException error) {}

    private final List<Route> routes = new ArrayList<>();
    private final List<Route> used = new ArrayList<>();
    public final List<String> requests = new ArrayList<>();

    public FakeHttpFetcher on(String urlContains, int status, String body) {
        routes.add(new Route(urlContains, status, body, null));
        return this;
    }

    public FakeHttpFetcher failOn(String urlContains, IOException error) {
        routes.add(new Route(urlContains, 0, null, error));
        return this;
    }

    @Override
    public HttpResult get(String url, Map<String, String> headers) throws IOException {
        requests.add(url);
        Route match = null;
        Route last = null;
        for (Route r : routes) {
            if (!url.contains(r.contains())) continue;
            last = r;
            if (!used.contains(r)) { match = r; break; }
        }
        if (match == null) match = last;
        if (match == null) throw new AssertionError("unscripted request: " + url);
        if (!used.contains(match)) used.add(match);
        if (match.error() != null) throw match.error();
        return new HttpResult(match.status(), match.body());
    }
}
