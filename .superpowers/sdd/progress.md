# SDD Progress — Volatility MS Market Data Plan

Plan: docs/superpowers/plans/2026-06-29-volatility-market-data.md
Repo: volatility-ms (has its own git at /home/yasser/Desktop/Big-5/financeKit/volatility-ms)
Merge base: 0ae89d3b2d9eb3c0e304976ec0d8b5fe6583083a

## Tasks

- [x] Task 1: Delete finrisk-web, clean docker-compose + pom.xml
- [x] Task 2: MarketDataProvider interface + PricePoint record
- [x] Task 3: FmpConfig + FmpMarketDataProvider
- [x] Task 4: upsertForDate on AssetPriceHistoryDao
- [x] Task 5: MarketDataService + tests (TDD)
- [x] Task 6: Wire sync endpoint in AssetController
- [x] Task 7: Full test run + final cleanup

## Completed

Task 1: complete (commit fe75934, review clean)
Task 2: complete (commit 90af8dc, review clean)
Task 3: complete (commits 7f4537d..23dbcab, review clean)
Task 4: complete (commits 23dbcab..a99f4d5; review approved, human chose CompanyProfile.isUnknown() over the "Unknown" string check; fix a99f4d5; plan updated for Task 6)
Task 5: complete (commits a99f4d5..b9f7b36, review clean)
Task 6: complete (commits b9f7b36..b19cdbd; review found 2 plan-mandated Important issues, human chose fixes: quote fallback for shares, WARN log + clearer peer-data message; fix b19cdbd re-reviewed clean; plan updated)
Task 3: complete (commit 6f7f1d2, review clean)
Task 4: complete (commit 1c004bf, review clean)
Task 5: complete (commit e6228d9, review clean — @Mock Asset → concrete Stock, Mockito sealed-interface constraint)
Task 6: complete (commit 524f9de, review clean)
Task 7: complete (no new commit — 16/16 green)
Fix commit: 2127ec4 (docker-compose FMP_API_KEY, FmpConfig encapsulation, failure logging) — re-review approved
Task 7: complete (no new commit — all clean, 16/16 tests green)

## Minor findings to surface at final review

(none yet)


---
# SDD Progress — Java Modular Monolith (this plan; the section above is an older, finished plan)

Plan: docs/superpowers/plans/2026-11-19-java-modular-monolith.md
Branch: refactor/java-monolith (from master 1d72794)
Note: Docker daemon was not running at start (Docker Desktop socket). Tasks 9, 10, 12 need it for IT/compose verification.

## Completed

Task 1: complete (commits 1d72794..a751094, review clean)
Task 2: complete (commits a751094..7f4537d; review approved, then human decided other non-200/404 statuses = unavailable; fix 7f4537d, plan updated for Yahoo)

## Minor findings to surface at final review

- T1: SymbolPolicy regex has redundant ^/$ (harmless with trim); normalize(null) NPE unpinned; ValuationMetric blank-input test missing.
- T2: JdkHttpFetcher untested; URI.create IAE on a malformed baseUrl could carry the key in its message (failover logs class name only); fundamentals() has no partial-failure test/doc; no test for invalid-JSON/empty body; `exchange=NYSE,NASDAQ` comma unencoded; FakeHttpFetcher `used` list grows (test-only).
- T3: forgetCrumb() race on concurrent 401s (compare-and-clear would avoid a redundant re-handshake); crumb() holds the monitor across two network calls; untested: second 401 after retry, 404 from summary endpoint; cookie-fetch status ignored (diagnostics only).
- T4: available()/name() outside try in FailoverMarketData (a misbehaving source could throw); log subject for fetchPeers is the raw sector (CR/LF injection); cache key normalisation not tied to SymbolPolicy.normalize and MarketDataConfiguration uses toLowerCase() without Locale.ROOT; cached lists shared by reference (no List.copyOf); cold-key stampede (getIfPresent+put not atomic); no test for TTL wiring, Spring property binding (covered by Task 10 FullStackIT), or log content; quoteAndPeersFailOverToo name overstates the peers half.
- T5: domain accepts non-finite/nonsensical rates (discountRate <= -1, NaN/Infinity fcf or rates; JSON input cannot carry NaN/Infinity so only matters for non-web callers); no cap on number of DCF stages (web caps at 20); PeerStats keeps +/-Infinity (Inf-Inf = NaN in quantile) and signal(NaN) = FAIRLY_VALUED, of(null) NPE; upside expression duplicated 3x (Rates.upside would dedupe); test gaps: zero/negative price, exact q1/q3 boundary, Verdict -0.10 boundary for FAIRLY/OVERVALUED, highGrowthRate with price; valuation pom has web+validation deps unused until Task 7.
- T6: analyze fetches 50 peers before the subject's own metric (fail-fast order); compare runs analyze before dcf validation; peer set may include the subject; misleading 'No dividend' message for explicit zero/negative dividend; negative explicit Lynch dividend unchecked; no test captures the WARN log; analyze rethrow lacks the brief's explanatory comment; import order cosmetic.
Task 7: complete (commits b19cdbd..7398418; review approved, plan-mandated Important fixed by human decision: null stage -> 400, rate required; valuation 47 tests pass)
- T7 minor: see review output /tmp/claude-1000/-home-yasser-Desktop-Development-Personal-Big-5-financeKit/d4f64494-cb02-4826-98df-e0a3de2dbd2d/tasks/a97a5618e846f7561.output (triage at final review). Plan Task 7 test snippet lacks the two new tests (added in code at 7398418).
Base for Task 8: 7398418
