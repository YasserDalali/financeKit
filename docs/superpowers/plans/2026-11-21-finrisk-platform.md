# FinRisk Platform Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn the Java modular monolith into the FinRisk platform: a multi-source market-data layer with per-resource waterfalls and a Postgres store, user-private portfolios with role-based access over shared market data, the five analysis lenses as REST APIs, and a deploy on Render + Prisma Postgres + Vercel.

**Architecture:** Maven modules under `backend/`. The domain contexts (`valuation`, `risk`/`portfolio`) depend only on the pure-Java data ports in `marketdata-api`. `marketdata` implements those ports with one `Waterfall` per resource over source adapters, backed by a Postgres store that keeps history and serves stale data with a flag when every source fails. `identity` owns users, roles and JWT auth. `app` wires everything. Refresh runs on visit (boot check + stale-while-revalidate), never on a schedule.

**Tech Stack:** Java 21, Spring Boot 3.3.6 (web, validation, jdbc, security, oauth2-resource-server), Flyway, PostgreSQL (Prisma Postgres in production, Testcontainers in tests), Caffeine, JUnit 5, AssertJ, Mockito, ArchUnit, Docker. Frontend landing on Vercel (unchanged).

**Design sources (read these, they are the spec):**
- `docs/data-sources/inventory.md` — every free source, limits, terms
- `docs/data-sources/waterfall.md` and `waterfall.py` — layer order per resource
- `docs/data-sources/contracts.md` — objectives, canonical fields, layer-by-layer field mapping, waterfall rules
- `docs/data-sources/caching.md` — storage classes, freshness windows, compliance, Postgres + Caffeine, seed universe, refresh on visit
- `docs/openapi/finrisk.yaml` — the public HTTP contract (written alongside this plan)

**Supersedes:** Tasks 8–14 of `docs/superpowers/plans/2026-11-19-java-modular-monolith.md`. Its Tasks 1–7 are done (commits a751094..7398418, ledger `.superpowers/sdd/progress.md`). Code and text from its Tasks 9–14 are reused here where they still fit.

## Global Constraints

- Java 21; Spring Boot parent `3.3.6`; group id `com.finrisk`; version `0.1.0-SNAPSHOT`; all modules under `backend/`.
- Module dependencies: `valuation` and `risk` depend on `marketdata-api` (never `marketdata`). `risk` may depend on `identity` in its `web` package only. `app` depends on everything. Enforced by Maven and ArchUnit (Task 23).
- Data ports never throw. Every port method returns `Optional<Sourced<T>>`; empty means no layer and no stored copy had usable data.
- A source adapter returns empty for "no data for this key" and throws `SourceUnavailableException` for transport errors, HTTP 401/403/429/5xx, and vendor limit bodies. Messages and logs never contain URLs with keys, or keys.
- A layer's answer counts only if every required field is present. Required fields are checked in canonical record constructors (`Objects.requireNonNull`); adapters drop rows that fail; a layer whose rows all fail returns empty.
- No field-level mixing across layers: one answer comes from one layer. Joins happen in the domain.
- Prices are stored raw (unadjusted close) with dividends and splits; `PricePoint.close` returned by `PriceData.daily` is total-return adjusted, computed on read.
- FRED results are never persisted and never served stale (terms forbid storing).
- Every stored market-data row has `source` and `fetched_at` columns.
- No cron, no `@Scheduled`. Refresh runs only on application start and on request (stale-while-revalidate).
- Background refresh uses one fixed pool of 2 threads. Per-source budgets (rate and monthly/daily caps) are enforced; an empty budget skips the layer.
- No test touches the network. HTTP is faked through `HttpFetcher`. Database tests use Testcontainers `postgres:16-alpine` and are named `*IT.java` (run by failsafe, need Docker).
- Money and prices persist as `NUMERIC(19,4)`; rates and ratios as `NUMERIC(19,8)`. Analytics maths stays `double`.
- One Postgres database, three schemas: `marketdata`, `identity`, `portfolio`. Schema changes only through Flyway, one history table, versions `1.x` marketdata, `2.x` identity, `3.x` portfolio, `spring.flyway.out-of-order=true`. Migrations live in each module under `src/main/resources/db/migration/<schema>/`.
- Hikari `maximumPoolSize=5` (Prisma Postgres connection limits). Prisma Postgres free plan: 200k operations/month, 2 GB storage. Hot reads go through Caffeine so repeated requests cost zero database operations.
- All endpoints live under `/api/v1` and follow `docs/openapi/finrisk.yaml` exactly. Task 22 adds a test that fails when a mapped endpoint is missing from the spec or a spec path is not mapped.
- Every endpoint except `POST /api/v1/auth/register`, `POST /api/v1/auth/login` and `GET /api/v1/health` requires `Authorization: Bearer <jwt>`.
- Errors use the `Error` body from the spec: `{ "code", "message", "details" }`. Codes: `VALIDATION_ERROR` 400, `UNAUTHENTICATED` 401, `FORBIDDEN` 403, `NOT_FOUND` 404, `CONFLICT` 409, `NOT_APPLICABLE` 422, `RATE_LIMITED` 429, `DATA_UNAVAILABLE` 503.
- The backend reads `PORT` (default 8080).
- Environment variables (all optional except the first two in production): `DATABASE_URL` (`postgres://user:pass@host:port/db?sslmode=require`), `JWT_SECRET` (≥ 32 bytes), `SEC_USER_AGENT` (default `FinRisk personal project admin@example.com`, must be overridden), `TIINGO_API_KEY`, `ALPACA_KEY_ID`, `ALPACA_SECRET_KEY`, `FINNHUB_API_KEY`, `BLS_API_KEY`, `BEA_API_KEY`, `EIA_API_KEY`, `COMTRADE_API_KEY`, `FRED_API_KEY`, `OPENFIGI_API_KEY`, `YAHOO_ENABLED` (default `true`), `CORS_ORIGINS` (default `http://localhost:5173`), `SEED_ON_START` (default `true`). A source with no key reports `available() == false` and is skipped.
- Never commit secrets or `.env`. Commit only `.env.example`.
- End every commit message with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Decisions to confirm before executing

Defaults chosen so the plan is complete. Each is cheap to change now.

1. **One actor, private data (decided 2026-11-21).** The only actor is the investor. There are no tenants, workspaces, members or demo visitors. Accounts, holdings and transactions belong to one user and are visible only to that user: another user's account id returns `404`, never `403`, so existence does not leak. Market data and the asset catalog are global, stored once and shared by every user.
2. **Roles.** `USER` (everything on their own portfolio, all lenses, all market data) and `ADMIN` (also asset price overrides and `GET /data/status`). One role per user, stored on the user.
3. **Auth.** Email + password (BCrypt), backend-issued JWT (HS256, `JWT_SECRET`, 12 h, claims `sub`=user id, `email`, `role`). Validated with Spring Security's resource server. No refresh tokens, no OAuth providers, no email verification (personal demo).
4. **Ownership from the token.** The owner of new portfolio data is the authenticated user; no user id travels in paths or bodies. The legacy `/api/v1/users` endpoints are removed; `/auth/register` and `/me` replace them. `GET /users/{userId}/accounts` becomes `GET /accounts` (the caller's accounts).
5. **Rate limits.** In-memory token buckets (no new dependency): 120 requests/min per user, 10/min per IP on `/auth/*`. 429 with `Retry-After`. Per instance only; fine for one Render instance.
6. **Partial Task 8 output.** `backend/risk/` (132 files) and one line in `backend/pom.xml` were left by a stopped run. Task 14 Step 1 builds and tests it; if it is green it is kept, otherwise it is deleted and the import is redone from the steps in Task 14.
7. **Out of scope:** `hybrid-rag` and the documents feature (removed from the project, commit 0509e1c), multi-tenancy, a logged-in dashboard frontend (separate plan; only the landing exists), OECD (World Bank and IMF cover global macro), news sentiment, geopolitical signals, price targets, estimates, supply-chain data, issuer holdings CSVs (terms unread), Alpha Vantage, Massive, FMP (removed in Task 13).
8. **Docker.** Testcontainers ITs and compose need Docker running. If Docker is unavailable when a task runs, the task reports its ITs as not run; unit tests must still pass.

## File structure

```
backend/
  pom.xml                       modules: marketdata-api, marketdata, valuation, identity, risk, app
  marketdata-api/               PURE JAVA. canonical records + 5 ports + Sourced/Freshness
    src/main/java/com/finrisk/marketdata/
      Sourced.java Freshness.java SymbolPolicy.java
      PriceData.java ReferenceData.java FundamentalsData.java MacroData.java SignalsData.java
      PricePoint.java RatePoint.java Tenor.java
      CompanyProfile.java Sector.java SecurityType.java Peer.java FundHoldings.java EtfHolding.java
      FinancialStatement.java PeriodType.java LineItem.java Dividend.java
      MacroSeries.java MacroSeriesId.java Observation.java Frequency.java
      CountrySeries.java GlobalIndicator.java FactorReturn.java Factor.java DateRange.java
      TradeFlow.java FlowDirection.java
      Holder.java InsiderTrade.java Filing.java RecommendationTrend.java EarningsEvent.java
      ValuationMetric.java      (kept)
  marketdata/                   ADAPTERS + STORE (Spring)
    src/main/java/com/finrisk/marketdata/
      source/      Source HttpFetcher JdkHttpFetcher SourceUnavailableException SourceBudget BudgetLimits
                   feeds: PriceFeed CorporateActionFeed RateFeed ProfileFeed PeerFeed HoldingsFeed
                          StatementFeed MacroFeed CountryFeed FactorFeed RecessionFeed TradeFeed
                          InstitutionalFeed InsiderFeed FilingFeed RecommendationFeed EarningsFeed
                   PriceBar Split
      waterfall/   Waterfall WaterfallMarketData LayerOrderProperties
      store/       ResourcePolicy ResourcePolicies StoreClass FetchLog FetchLogRepository
                   PriceStore CorporateActionStore StatementStore MacroStore HoldingsStore
                   InstitutionalStore InsiderStore FilingStore RatingStore SnapshotStore
                   StoredResource SingleFlight RefreshExecutor PriceAdjuster
      shared/      IdentifierResolver SectorTaxonomy UsGaapConcepts SeriesCatalog
      sec/ tiingo/ alpaca/ yahoo/ treasury/ finnhub/ bls/ bea/ nyfed/ nber/ fred/
      eia/ worldbank/ imf/ comtrade/ french/ shiller/ openfigi/
      seed/        SeedUniverse BootRefresh
      MarketDataConfiguration MarketDataProperties DataStatusController
    src/main/resources/
      db/migration/marketdata/V1_1__store.sql
      seed-universe.txt  nber-recessions.csv
  valuation/                    (exists) moves onto FundamentalsData/ReferenceData/PriceData in Task 13
  identity/                     USERS, ROLES, AUTH
    src/main/java/com/finrisk/identity/
      domain/       User Role AuthenticatedUser
      application/  RegistrationService AuthService TokenService
      infrastructure/ JdbcUserRepository
      web/          AuthController MeController CurrentUserResolver
                    SecurityConfiguration RateLimitFilter IdentityExceptionHandler
    src/main/resources/db/migration/identity/V2_1__identity.sql
  risk/                         PORTFOLIO + RISK + new lenses
    src/main/java/com/finrisk/
      shared/ portfolio/ risk/  (from Task 14)
      fundamentals/ intel/ stress/   (Tasks 19–21)
    src/main/resources/db/migration/portfolio/V3_1__schema.sql ... V3_4__audit.sql
  app/                          entry point, DatabaseUrl, full-stack IT, OpenApiConformanceIT, ArchitectureTest
docs/openapi/finrisk.yaml
Dockerfile  docker-compose.yml  render.yaml  .env.example
```

## Shared interfaces (exact signatures every task uses)

### `marketdata-api` (package `com.finrisk.marketdata`)

```java
public record Freshness(String source, java.time.Instant fetchedAt, boolean stale) {}
public record Sourced<T>(T value, Freshness freshness) {}

public enum Tenor { M3, Y2, Y10 }
public enum Sector { COMMUNICATION, CONSUMER_DISCRETIONARY, CONSUMER_STAPLES, ENERGY, FINANCIALS,
                     HEALTH_CARE, INDUSTRIALS, INFORMATION_TECHNOLOGY, MATERIALS, REAL_ESTATE, UTILITIES, UNKNOWN }
public enum SecurityType { STOCK, FUND }
public enum PeriodType { ANNUAL, QUARTER }
public enum LineItem { REVENUE, GROSS_PROFIT, OPERATING_INCOME, NET_INCOME, DEPRECIATION, INTEREST_EXPENSE,
                       OPERATING_CASH_FLOW, CAPEX, TOTAL_ASSETS, TOTAL_LIABILITIES, EQUITY, CASH, TOTAL_DEBT,
                       CURRENT_ASSETS, CURRENT_LIABILITIES, EPS_DILUTED, SHARES_DILUTED, SHARES_OUTSTANDING,
                       DIVIDENDS_PER_SHARE }
public enum Frequency { DAILY, WEEKLY, MONTHLY, QUARTERLY, ANNUAL }
public enum MacroSeriesId { CPI, UNEMPLOYMENT, REAL_GDP, FED_FUNDS, T10Y, WTI, BRENT, NATGAS, GOLD, COPPER }
public enum GlobalIndicator { GDP_GROWTH, INFLATION, UNEMPLOYMENT }
public enum Factor { MKT_RF, SMB, HML, RF, SHILLER_REAL_PRICE, SHILLER_CPI }
public enum FlowDirection { IMPORT, EXPORT }

// required fields (non-null) are the ones checked with Objects.requireNonNull in the compact constructor
public record PricePoint(LocalDate date, BigDecimal close) {}                 // date*, close* (adjusted)
public record RatePoint(LocalDate date, Tenor tenor, BigDecimal rate) {}       // all required, rate decimal (0.0525)
public record CompanyProfile(String symbol, String name, Sector sector, SecurityType type, String industry) {}
                                                                               // symbol*, name*, sector*, type*
public record Peer(String symbol, String companyName) {}                      // symbol*
public record EtfHolding(String symbol, String name, BigDecimal weight) {}    // symbol*, weight* (0..1)
public record FundHoldings(String fund, LocalDate asOf, BigDecimal coverage, List<EtfHolding> holdings) {} // all*
public record FinancialStatement(LocalDate periodEnd, PeriodType periodType, LocalDate filed,
                                 Map<LineItem, BigDecimal> items) {}          // periodEnd*, periodType*, filed*, items*;
                                 // items must contain REVENUE, NET_INCOME, OPERATING_CASH_FLOW and CAPEX, else IllegalArgumentException
public record Dividend(LocalDate exDate, BigDecimal amount) {}                // both*
public record Observation(LocalDate date, BigDecimal value) {}                // both*
public record MacroSeries(MacroSeriesId id, String unit, Frequency frequency, List<Observation> points) {} // all*
public record CountrySeries(GlobalIndicator indicator, String iso3, List<Observation> points) {}          // all*
public record FactorReturn(java.time.YearMonth month, Factor factor, BigDecimal value) {}                // all*
public record DateRange(LocalDate start, LocalDate end) {}                    // start*, end nullable = ongoing
public record TradeFlow(int year, String reporter, String partner, FlowDirection flow,
                        BigDecimal valueUsd, String hsCode) {}                // hsCode nullable = all goods
public record Holder(String holder, long shares, LocalDate reportDate, BigDecimal valueUsd, Long changeShares) {}
public record InsiderTrade(String insider, LocalDate date, String code, BigDecimal shares, boolean acquired,
                           BigDecimal price, BigDecimal sharesAfter, String role) {} // insider*, date*, code*, shares*
public record Filing(String form, LocalDate filed, String accession, String url, LocalDate periodOfReport) {}
public record RecommendationTrend(java.time.YearMonth month, int strongBuy, int buy, int hold, int sell, int strongSell) {}
public record EarningsEvent(String symbol, LocalDate date, String timing) {}  // timing nullable: "bmo" | "amc"

public interface PriceData {
    Optional<Sourced<List<PricePoint>>> daily(String symbol, LocalDate from, LocalDate to);
    Optional<Sourced<List<RatePoint>>> riskFree(Tenor tenor, LocalDate from, LocalDate to);
}
public interface ReferenceData {
    Optional<Sourced<CompanyProfile>> profile(String symbol);
    Optional<Sourced<List<Peer>>> peers(String symbol, int limit);
    Optional<Sourced<FundHoldings>> holdings(String fundSymbol);
}
public interface FundamentalsData {
    Optional<Sourced<List<FinancialStatement>>> statements(String symbol, PeriodType type, int years);
    Optional<Sourced<List<Dividend>>> dividends(String symbol, LocalDate from, LocalDate to);
}
public interface MacroData {
    Optional<Sourced<MacroSeries>> series(MacroSeriesId id, LocalDate from, LocalDate to);
    Optional<Sourced<CountrySeries>> country(GlobalIndicator indicator, String iso3, int fromYear, int toYear);
    Optional<Sourced<List<FactorReturn>>> factors(Set<Factor> factors, java.time.YearMonth from, java.time.YearMonth to);
    Optional<Sourced<List<DateRange>>> recessions();
    Optional<Sourced<List<TradeFlow>>> trade(String reporterIso3, String partnerIso3, String hsCode, int year);
}
public interface SignalsData {
    Optional<Sourced<List<Holder>>> institutional(String symbol);
    Optional<Sourced<List<InsiderTrade>>> insiders(String symbol, LocalDate since);
    Optional<Sourced<List<Filing>>> filings(String symbol, Set<String> forms, int limit);
    Optional<Sourced<List<RecommendationTrend>>> recommendations(String symbol);
    Optional<Sourced<EarningsEvent>> nextEarnings(String symbol);
}
```

`SymbolPolicy` and `ValuationMetric` stay. `MarketData`, `Quote`, `Fundamentals` and the old `CompanyProfile(symbol, sector, industry, companyName)` are deleted in Task 13 after `valuation` moves off them; until then the new `CompanyProfile` lives in the same package, so Task 1 renames the old one to `LegacyCompanyProfile` and updates its users.

### `marketdata` (package `com.finrisk.marketdata.*`)

```java
// source/
public interface Source { String name(); boolean available(); }
public record PriceBar(LocalDate date, BigDecimal close) {}                  // raw, unadjusted
public record Split(LocalDate exDate, BigDecimal ratio) {}                   // 4-for-1 = 4
public interface PriceFeed extends Source { List<PriceBar> bars(String symbol, LocalDate from, LocalDate to); }
public interface CorporateActionFeed extends Source {
    List<Dividend> dividends(String symbol, LocalDate from, LocalDate to);
    List<Split> splits(String symbol, LocalDate from, LocalDate to); }
public interface RateFeed extends Source { List<RatePoint> rates(Tenor tenor, LocalDate from, LocalDate to); }
public interface ProfileFeed extends Source { Optional<CompanyProfile> profile(String symbol); }
public interface PeerFeed extends Source { List<Peer> peers(String symbol, int limit); }
public interface HoldingsFeed extends Source { Optional<FundHoldings> holdings(String fundSymbol); }
public interface StatementFeed extends Source { List<FinancialStatement> statements(String symbol, PeriodType type); }
public interface MacroFeed extends Source { Optional<MacroSeries> series(MacroSeriesId id, LocalDate from, LocalDate to); }
public interface CountryFeed extends Source { Optional<CountrySeries> country(GlobalIndicator i, String iso3, int fromYear, int toYear); }
public interface FactorFeed extends Source { List<FactorReturn> factors(Set<Factor> f, YearMonth from, YearMonth to); }
public interface RecessionFeed extends Source { List<DateRange> recessions(); }
public interface TradeFeed extends Source { List<TradeFlow> flows(String reporter, String partner, String hsCode, int year); }
public interface InstitutionalFeed extends Source { List<Holder> holders(String symbol); }
public interface InsiderFeed extends Source { List<InsiderTrade> trades(String symbol, LocalDate since); }
public interface FilingFeed extends Source { List<Filing> filings(String symbol, Set<String> forms, int limit); }
public interface RecommendationFeed extends Source { List<RecommendationTrend> trends(String symbol); }
public interface EarningsFeed extends Source { Optional<EarningsEvent> next(String symbol); }
// every feed method: empty = no data, SourceUnavailableException = broken now

public final class SourceUnavailableException extends RuntimeException { public SourceUnavailableException(String sourceName, String reason) }
public interface HttpFetcher { HttpResult get(java.net.URI uri, Map<String,String> headers); }   // exists; HttpResult(int status, String body)
public final class SourceBudget {            // one per source, in-memory token bucket + persisted counter
    public SourceBudget(String source, BudgetLimits limits, FetchLogRepository counters, java.time.Clock clock);
    public boolean tryAcquire();             // false = skip this layer now
}
public record BudgetLimits(int perMinute, int perDay, int perMonth) {}      // 0 = unlimited

// waterfall/
public final class Waterfall<F extends Source> {
    public Waterfall(String resource, List<F> layers, Map<String, SourceBudget> budgets, java.time.Clock clock);
    public <T> Optional<Sourced<T>> first(Function<F, Optional<T>> call);
    public <T> Optional<Sourced<List<T>>> firstList(Function<F, List<T>> call);   // empty list = no data
    public List<String> layerNames();
}
// skips !available() layers and layers whose budget is empty; catches SourceUnavailableException
// and any RuntimeException per layer (logs resource, layer, exception class only); never throws.

// store/
public enum StoreClass { IMMUTABLE, REVISABLE, SNAPSHOT, LIVE_ONLY }
public record ResourcePolicy(String resource, StoreClass storeClass, java.time.Duration freshTtl,
                             java.time.Duration revisionWindow, java.time.Duration maxStale) {}
public final class ResourcePolicies { public static ResourcePolicy of(String resource); }  // values = caching.md §2
public final class StoredResource {
    // read order: fresh stored → live loader → stale stored (≤ maxStale, stale=true) → empty
    public <T> Optional<Sourced<T>> read(String resource, String key,
        Supplier<Optional<Sourced<T>>> stored,            // what the store holds now (stale flag false)
        Supplier<Optional<Sourced<T>>> live,              // the waterfall call
        Consumer<Sourced<T>> save);                       // persist a live answer (skipped for LIVE_ONLY)
}
public final class SingleFlight { public boolean tryRun(String resource, String key, Runnable work); } // pg advisory xact lock
public final class RefreshExecutor { public void submit(String resource, String key, Runnable work); } // 2 threads, dedupes keys
public final class PriceAdjuster { public static List<PricePoint> adjust(List<PriceBar> raw, List<Dividend> divs, List<Split> splits); }

// shared/
public final class IdentifierResolver { Optional<String> cik(String symbol); Optional<String> cusip(String symbol);
    Optional<String> symbolForCusip(String cusip); boolean isFund(String symbol); }
public final class SectorTaxonomy { static Sector fromSic(int sic); static Sector fromFinnhub(String industry);
    static Sector fromYahoo(String sector); }
public final class UsGaapConcepts { static Optional<LineItem> lineItemFor(String concept);
    static List<String> conceptsFor(LineItem item); }
public final class SeriesCatalog { static Optional<String> code(String source, MacroSeriesId id);
    static String unit(MacroSeriesId id); static Frequency frequency(MacroSeriesId id); }

// waterfall/
public final class WaterfallMarketData implements PriceData, ReferenceData, FundamentalsData, MacroData, SignalsData {}
```

Resource names (used as `resource` strings in policies, fetch log, layer config, budgets):
`prices`, `corporate_actions`, `risk_free`, `profile`, `peers`, `fund_holdings`, `statements`, `us_macro`, `global_macro`, `factors`, `recessions`, `commodities`, `trade_flows`, `institutional`, `insiders`, `filings`, `ratings`, `earnings_calendar`, `identifiers`.

Default layer order (`finrisk.data.layers.<resource>=a,b,c`, from `waterfall.md`; source names are the `name()` values):
`prices=alpaca,tiingo,yahoo` · `corporate_actions=alpaca,tiingo,yahoo,sec` · `risk_free=treasury,fred` · `profile=sec,finnhub,yahoo` · `peers=finnhub,sec` · `fund_holdings=sec,yahoo` · `statements=sec,finnhub,yahoo` · `us_macro=bls,bea,treasury,nyfed,fred` · `global_macro=worldbank,imf` · `factors=french,shiller` · `recessions=nber,fred` · `commodities=eia,imf,fred` · `trade_flows=comtrade,imf` · `institutional=sec,yahoo` · `insiders=sec,finnhub` · `filings=sec,finnhub` · `ratings=finnhub,yahoo` · `earnings_calendar=yahoo,finnhub`

### `identity` (package `com.finrisk.identity`)

```java
public enum Role { USER, ADMIN }
public record AuthenticatedUser(long userId, String email, Role role) {
    public boolean admin() { return role == Role.ADMIN; }
    public void requireAdmin() { if (!admin()) throw new ForbiddenException("Admin role required"); } }
// Controllers declare an AuthenticatedUser parameter; CurrentUserResolver builds it from the validated JWT.
// Portfolio repositories take the user id and filter by owner, so a foreign account id is simply not found (404).
```

## API surface (contract summary; full schemas in `docs/openapi/finrisk.yaml`)

| Area | Endpoints | Auth |
|---|---|---|
| Health | `GET /api/v1/health` | public |
| Auth | `POST /auth/register`, `POST /auth/login`, `GET /me` | public / public / user |
| Accounts | `GET /accounts`, `POST /accounts`, `GET /accounts/{id}`, `POST /accounts/{id}/deposit`, `POST /accounts/{id}/withdraw` | user, own accounts only |
| Trades | `POST /transactions/buy`, `POST /transactions/sell`, `GET /accounts/{accountId}/transactions` | user, own accounts only |
| Assets (shared catalog) | `GET /assets`, `POST /assets`, `GET /assets/{id}`, `PUT /assets/{id}/price`, `GET /assets/{id}/price-history`, `POST /assets/{id}/sync-prices` | user; `PUT price` ADMIN |
| Portfolio | `GET /accounts/{accountId}/{portfolio,profit-loss,value-history}` | user, own accounts only |
| Risk lens | `GET /accounts/{accountId}/{risk,beta,sector-exposure,diversification,correlation,drawdown,alpha,downside,etf-look-through,etf-overlap,factor-exposure,geography,monte-carlo,risk-profile,risk-fit}` | user, own accounts only |
| Risk profile | `GET /risk-profile/questionnaire`, `PUT`/`GET /accounts/{accountId}/risk-profile`, `GET /accounts/{accountId}/risk-fit` (design: `docs/risk-profile.md`) | user, own accounts only |
| Valuation lens | `POST /valuation/{dcf,ddm,lynch,analyze,compare}` | user |
| Market data | `GET /market/{symbol}/prices`, `GET /market/{symbol}/profile`, `GET /market/{symbol}/peers`, `GET /market/funds/{symbol}/holdings`, `GET /market/rates/risk-free` | user |
| Fundamentals lens | `GET /fundamentals/{symbol}/statements`, `GET /fundamentals/{symbol}/ratios` | user |
| Stress lens | `GET /macro/series/{seriesId}`, `GET /macro/countries/{iso3}/{indicator}`, `GET /macro/factors`, `GET /macro/recessions`, `GET /macro/trade`, `GET /stress/scenarios`, `POST /accounts/{accountId}/stress` | user (stress: own accounts only) |
| Intel lens | `GET /intel/{symbol}/{insiders,institutional,filings,recommendations,next-earnings}`, `GET /accounts/{accountId}/signals` | user (signals: own accounts only) |
| Data ops | `GET /data/status` | ADMIN |

Every market-data response body carries `freshness: { source, fetchedAt, stale }`. Account analytics that read market data for several symbols carry `dataNotices: [ { symbol, resource, source, fetchedAt, stale } ]` listing every stale or missing input. A metric whose required input is missing is `null` and named in `dataNotices`.

### Schema and DTO names (Java web records use the same name as the OpenAPI schema)

Dates are ISO `YYYY-MM-DD`, months `YYYY-MM`, instants ISO-8601 UTC. Decimals are JSON numbers.

- Common: `Error{code, message, details}`, `PageMeta` (existing), `Freshness{source, fetchedAt, stale}`, `DataNotice{symbol, resource, source, fetchedAt, stale, missing}`, `HealthResponse{status, database}`
- Auth: `RegisterRequest{email, password, displayName}` (password 12–128 chars), `LoginRequest{email, password}`, `TokenResponse{token, expiresAt, user: MeResponse}`, `MeResponse{id, email, displayName, role}`
- Market: `PriceSeriesResponse{symbol, points: [PricePointDto{date, close}], freshness}`, `ProfileResponse{symbol, name, sector, type, industry, freshness}`, `PeersResponse{symbol, peers: [PeerDto{symbol, companyName}], freshness}`, `FundHoldingsResponse{fund, asOf, coverage, holdings: [HoldingWeight{symbol, name, weight}], freshness}`, `RateSeriesResponse{tenor, points: [RatePointDto{date, rate}], freshness}`
- Fundamentals: `StatementsResponse{symbol, periodType, statements: [StatementDto{periodEnd, periodType, filed, items: {LINE_ITEM: number}}], freshness}`, `RatiosResponse{symbol, asOf, grossMargin, operatingMargin, netMargin, roe, roa, currentRatio, debtToEquity, fcfMargin, interestCoverage, peTtm, psTtm, evToEbitda, freshness, dataNotices}` (every ratio nullable)
- Macro: `MacroSeriesResponse{id, unit, frequency, points: [ObservationDto{date, value}], freshness}`, `CountrySeriesResponse{indicator, iso3, points, freshness}`, `FactorsResponse{factors: [FactorReturnDto{month, factor, value}], freshness}`, `RecessionsResponse{recessions: [DateRangeDto{start, end}], freshness}`, `TradeFlowsResponse{flows: [TradeFlowDto{year, reporter, partner, flow, valueUsd, hsCode}], freshness}`
- Stress: `ScenarioResponse{id, name, kind (HISTORICAL | FACTOR_SHOCK), start, end, description}`, `StressRequest{scenarioId, shocks: FactorShocks{market, rates, oil, inflation}}` (exactly one of the two), `StressResultResponse{accountId, scenarioId, portfolioReturn, portfolioPnl, holdings: [HoldingStress{symbol, weight, estimatedReturn, method (OWN_HISTORY | BETA_PROXY | FACTOR_MODEL)}], dataNotices}`
- Intel: `InsidersResponse{symbol, trades: [InsiderTradeDto{insider, date, code, shares, acquired, price, sharesAfter, role}], netShares90d, freshness}`, `InstitutionalResponse{symbol, holders: [HolderDto{holder, shares, reportDate, valueUsd, changeShares}], freshness}`, `FilingsResponse{symbol, filings: [FilingDto{form, filed, accession, url, periodOfReport}], freshness}`, `RecommendationsResponse{symbol, trends: [RecommendationTrendDto{month, strongBuy, buy, hold, sell, strongSell}], freshness}`, `NextEarningsResponse{symbol, date, timing, freshness}`, `SignalsResponse{accountId, holdings: [HoldingSignals{symbol, insiderNetShares90d, latestRating: RecommendationTrendDto, nextEarnings}], dataNotices}`
- Ops: `DataStatusResponse{resources: [ResourceStatus{resource, layers, storedKeys, staleKeys, lastSuccess}], budgets: [BudgetStatus{source, usedToday, usedThisMonth, perMinute, perDay, perMonth}]}`
- Existing schemas from `risk-management-ms/openapi.yaml` keep their names (accounts, assets, transactions, portfolio, P&L, risk, beta, sector exposure, diversification). Risk extras use the existing Java DTO names: `CorrelationResponse`, `DrawdownResponse`, `AlphaResponse`, `DownsideResponse`, `LookThroughResponse`, `OverlapResponse`. All account analytics responses gain `dataNotices` (Task 19). `ValueHistoryResponse{accountId, currency, points: [ValuePoint{date, totalValue, holdingsValue, cash, netInvested}], dataNotices}` (rebuilt from transactions and stored prices) and `DrawdownResponse.series: [DrawdownPoint{date, drawdown}]` (underwater curve) are added in Task 19. Valuation uses its existing request records and outcome records.

Query parameters: prices `from`, `to` (default to = today, from = to − 1 year); statements `period` (`ANNUAL` default, `QUARTER`), `years` (default 5, max 20); peers `limit` (default 10, max 50); filings `forms` (comma list, default `10-K,10-Q,8-K`), `limit` (default 20, max 100); insiders `since` (default today − 1 year); macro `from`, `to`; countries `fromYear`, `toYear`; factors `factors` (comma list), `from`, `to` (`YYYY-MM`); trade `reporter`, `partner`, `hs` (optional), `year`; risk-free `tenor` (default `M3`), `from`, `to`.

### Contract decisions (the OpenAPI file governs; the backend changes to match)

- Valuation's unknown-ticker error code becomes `NOT_FOUND` (today `TICKER_NOT_FOUND`), and valuation adds `503 DATA_UNAVAILABLE` when no source and no stored copy has the inputs. Done in Task 13.
- `AccountResponse` keeps `userId` (the owner); `AccountCreateRequest` has no user id, the owner comes from the token.
- `GET /stress/scenarios` returns a plain array (small, unpaged list).
- Single-symbol market, fundamentals and intel endpoints: `404 NOT_FOUND` for an invalid or unknown symbol, `503 DATA_UNAVAILABLE` when no layer and no stored copy has data.
- Macro `from`/`to` and country `fromYear`/`toYear` are optional (full stored range when omitted); `factors` defaults to all factors; trade `reporter`, `partner`, `year` are required, `hs` optional.
- `Error` requires `code` and `message`; `code` is one of the eight global codes.

## Tasks

### Phase A — Data platform
- Task 1: Canonical records and the five data ports (`marketdata-api`)
- Task 2: Feeds, `Waterfall` and source budgets (in-memory)
- Task 3: Market-data store: Flyway schema `marketdata` and JDBC stores
- Task 4: Stored resources: policies, delta fetch, stale fallback, single flight, refresh executor, price adjustment
- Task 5: Shared adapters: `IdentifierResolver` (+ OpenFIGI), `SectorTaxonomy`, `UsGaapConcepts`, `SeriesCatalog`
- Task 6: SEC source: profile, statements, filings, Form 4 insiders, NPORT-P fund holdings, dividend facts, SIC peers
- Task 7: Price sources: Alpaca, Tiingo, Yahoo (reshaped), with the overlap check
- Task 8: Finnhub and Treasury sources
- Task 9: US macro sources: BLS, BEA, NY Fed, NBER, FRED (live only)
- Task 10: Global, commodity, trade and factor sources: EIA, World Bank, IMF, Comtrade, French, Shiller
- Task 11: Institutional holders: on-demand 13F bulk job
- Task 12: `WaterfallMarketData`, layer-order config, seed universe and boot refresh
- Task 13: Move valuation onto the new ports; delete `MarketData`, FMP and `FailoverMarketData`

### Phase B — Portfolio and risk on Postgres
- Task 14: Finish importing the risk code onto the new ports
- Task 15: Portfolio on Postgres: Flyway schema `portfolio`, atomic cash and trades

### Phase C — Tenancy and security
- Task 16: `identity` module: users, roles, register/login, JWT
- Task 17: Role checks and per-user ownership of portfolio data
- Task 18: Rate limiting, CORS and request limits

### Phase D — Lens APIs
- Task 19: Market-data and fundamentals API (with computed ratios)
- Task 20: Market-intelligence API and account signals
- Task 21: Stress testing: macro API, scenario catalog, scenario replay and factor shocks

### Phase E — App and delivery
- Task 22: `app` module, `DATABASE_URL` parsing, full-stack IT, OpenAPI conformance test
- Task 23: Architecture rules (ArchUnit)
- Task 24: Dockerfile and local docker-compose
- Task 25: Deploy: Render (backend), Prisma Postgres, Vercel (landing)
- Task 26: Retire the old services, update docs and `CLAUDE.md`

<!-- TASK BODIES -->
