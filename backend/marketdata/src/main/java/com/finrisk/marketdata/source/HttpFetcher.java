package com.finrisk.marketdata.source;

import java.io.IOException;
import java.util.Map;

/** The only way adapters touch the network. Tests replace it with a fake. */
public interface HttpFetcher {

    HttpResult get(String url, Map<String, String> headers) throws IOException, InterruptedException;

    record HttpResult(int status, String body) {}
}
