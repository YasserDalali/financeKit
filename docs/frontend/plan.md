# FinRisk web app: sitemap, pages and visuals

Status: plan, 2026-11-21. Source of truth for data: `docs/openapi/finrisk.yaml` (54 paths, 56 operations). Nothing here is wired to a live backend yet. Every screen runs on placeholder data until `VITE_USE_MOCKS=false`.

## 1. Where it lives

- `landing/` stays the marketing site (Vercel, `finance-kit-bay.vercel.app`). Its CTA links to the app.
- `web/` is the new app: Vite + React 19 + TypeScript + Tailwind 4, same design tokens as the landing (primary `#0014DC`, ink `#0A0B1F`, Phonic/Hanken Grotesk). Corners: a small radius, shadcn `--radius: 0.375rem` (6px), changed from the landing's sharp corners on the user's instruction of 2026-11-22 ("you might do a little radius"); the landing keeps 0. Charts: Apache ECharts only, one FinRisk theme. A second Vercel project.
- One actor: the investor. Roles `USER` and `ADMIN` (admin sees two extra screens).

## 2. Domain → pages

The backend contexts map one-to-one to app areas. Account-scoped lenses live under the account; symbol-scoped lenses live under the security.

| Context (OpenAPI tags) | Scope | App area |
|---|---|---|
| Identity (Auth) | user | `/login`, `/register`, `/settings` |
| Portfolio (Accounts, Transactions, Portfolio) | account | `/accounts`, `/accounts/:id` |
| Risk lens (Risk) | account | `/accounts/:id/risk` |
| Stress lens (Stress, Macro) | account + global | `/accounts/:id/stress`, `/macro` |
| Intel lens (Intel) | account + symbol | `/accounts/:id/signals`, `/securities/:symbol/intel` |
| Market data + Fundamentals (Market, Fundamentals) | symbol | `/securities/:symbol` |
| Valuation lens (Valuation) | symbol | `/valuation` |
| Asset catalog (Assets) | global | `/assets` |
| Data ops (Data) | admin | `/admin/data` |

## 3. Sitemap (19 routes)

```
/login                         public
/register                      public
/                              Overview (all my accounts)
/accounts                      Accounts list
/accounts/:id                  Account: holdings · transactions · cash        (tabs)
/accounts/:id/risk             Risk: score · market · drawdown · exposure · look-through   (tabs)
/accounts/:id/stress           Stress test the account
/accounts/:id/signals          Signals per holding
/securities                    Search a symbol
/securities/:symbol            Security overview   (tabs link to the 3 routes below)
/securities/:symbol/fundamentals
/securities/:symbol/intel
/securities/:symbol/holdings   Fund holdings (funds only)
/valuation                     Valuation workbench: DCF · DDM · Lynch · peers · compare   (tabs)
/macro                         Macro explorer: series · countries · factors · trade   (tabs)
/assets                        Asset catalog
/assets/:id                    Asset detail + price history (+ admin price override)
/settings                      Profile, sign out
/admin/data                    Data status (ADMIN only)
```

Dialogs, not pages: create account (optional opening deposit), the risk-tolerance wizard. Stress tests run live from sliders on the page. There is no manual trading and no cash movement: transactions are read-only history.

## 4. Pages, endpoints and visuals

Charts use shadcn `chart` (Recharts). Tables use shadcn `data-table` (TanStack Table). Every market-data block shows a `FreshnessBadge` (`stale: true` → amber "cached · as of …"). Every account analytic shows a `DataNotices` strip when the list is non-empty.

| Page | Endpoints | Visuals |
|---|---|---|
| Overview `/` | `GET /me`, `GET /accounts`, per account `portfolio`, `profit-loss`, `risk`, `signals` | KPI cards (total value, total P&L, average risk score); allocation donut by account; risk level badges; "next earnings" list; data-notice inbox. **API gap:** no portfolio value history endpoint, so a value-over-time line would be placeholder only. |
| Accounts `/accounts` | `GET/POST /accounts` | Card grid: name, cash, value, P&L sparkline-free delta; create-account dialog. |
| Account `/accounts/:id` | `portfolio`, `profit-loss`, `value-history`, `transactions` (paged, read-only) | Holdings data-table (value, weight bar, P&L colored); stacked bar cash vs holdings; P&L bar per holding; transactions table with pagination;  |
| Risk `/accounts/:id/risk` | `risk`, `beta`, `alpha`, `correlation`, `drawdown`, `downside`, `sector-exposure`, `diversification`, `etf-look-through`, `etf-overlap` | **Score:** radial gauge 0–100 + breakdown stacked bar. **Market:** beta bar per holding with reference line at 1.0; alpha stat card vs benchmark. **Correlation:** heatmap matrix (ECharts, blue scale). **Drawdown & downside:** max/current drawdown bars per holding; Sortino, downside deviation, worst-day stat cards. **Exposure:** sector horizontal bars; asset-type donut; HHI meter. **Look-through:** treemap of effective exposures; ETF overlap heatmap of pairs. |
| Stress `/accounts/:id/stress` | `GET /stress/scenarios`, `POST /accounts/:id/stress`, `GET /macro/recessions` | Scenario cards (historical vs factor shock); factor-shock form (sliders for market, rates, oil, inflation); result: portfolio impact stat (return and $), per-holding bar sorted worst first, method chip per holding (own history / beta proxy / factor model). |
| Signals `/accounts/:id/signals` | `GET /accounts/:id/signals` | Table per holding: insider net shares 90d (green/red bar), latest rating mini stacked bar, next earnings date chip. |
| Securities `/securities` | `GET /market/{symbol}/profile` | Search box, recent symbols, seed-universe quick picks. |
| Security `/securities/:symbol` | `prices`, `profile`, `peers`, `funds/{symbol}/holdings`, `fundamentals/statements`, `ratios`, `intel/*` | **Overview:** price area chart with 1M/6M/1Y/5Y range; profile card (sector, type, industry); peers table. **Fundamentals:** statements table (years as columns, annual/quarter toggle); revenue + net income bars; margin trend lines; ratio cards with null-safe "n/a". **Intel:** insider trades table + monthly net buying bars; top institutional holders bar; filings timeline; recommendation stacked bars by month; next-earnings badge. **Holdings (funds):** treemap + coverage meter. |
| Valuation `/valuation` | `POST /valuation/{dcf,ddm,lynch,analyze,compare}` | Forms per model (Zod-validated, stage editor for DCF); result: intrinsic value vs price "football field" bar; upside badge; peer analysis quartile band with the subject marker; compare view side by side. |
| Macro `/macro` | `macro/series`, `countries`, `factors`, `recessions`, `trade` | Multi-series line chart with recession shading (`ReferenceArea`); country indicator lines; factor cumulative-return lines; trade flows bars. |
| Assets `/assets`, `/assets/:id` | `GET/POST /assets`, `GET /assets/{id}`, `price-history`, `sync-prices`, `PUT price` | Paged table with type filter; price-history line; sync button; admin-only price override dialog. |
| Settings `/settings` | `GET /me` | Profile card, role, sign out. |
| Data status `/admin/data` | `GET /data/status` | Resource table (layers, stored, stale, last success); budget progress bars per source. |

### Changes on 2026-11-22

- **No screener and no index heatmap from our API.** We do not fetch 500 symbols. The Overview embeds TradingView's free Stock Heatmap widget (S&P 500, market cap, change, light theme, "Stock Heatmap by TradingView" link kept). It loads in a client component, is removed on unmount, and shows a quiet fallback when the script is blocked or offline; the Overview renders fully without it.
- **X-Ray** (`/xray`): what-if positions, look-through, overlap, sector and country (unknown shown, never guessed), risk contributors, fees and tax drag (fees show a dash: no expense-ratio source yet), rebalance ideas measured before and after.
- **Risk profile per account** (`docs/risk-profile.md`): a stepper wizard (intro, one question per screen, three parts, progress bar, back button, result screen with both scores, the limiting score, band, drawdown and volatility limits, flags in plain words). It opens as a dialog the first time an account's Risk page has no profile (skipping is remembered per account), from the account header button, and from the prompt after creating an account; it never blocks using the account. The Risk page leads with a **Fit with your tolerance** card: within / near (within 10 % of the limit) / above per metric, a dash plus a note when an input is stale or missing.
- **Fundamentals** shows trailing P/E history (`/market/{symbol}/pe-history`).
- Weekly refreshes of slow data run only from the wake-up check when due; with no visitors nothing runs (`docs/data-sources/caching.md` §7).

## 5. Front-end architecture

```
web/src/
  api/
    schema.d.ts        GENERATED  openapi-typescript   (paths, components)
    zod/zod.gen.ts     GENERATED  @hey-api/openapi-ts zod plugin (request/response schemas)
    types.ts           Schema<'Name'> shorthand
    client.ts          openapi-fetch client + auth middleware + mock fetch switch
    query.ts           openapi-react-query hooks ($api.useQuery('get', '/api/v1/...'))
  mocks/
    handlers.ts        typed handlers returning placeholder data
    data/              deterministic placeholder generators per domain
  env.ts               Zod-validated import.meta.env
  components/ui/       shadcn components (generated by the shadcn CLI)
  components/          FreshnessBadge, DataNotices, KpiCard, ...
  features/<area>/     pages and components per area (overview, accounts, risk, stress, securities, valuation, macro, assets, admin, auth)
  routes.tsx           react-router route table
```

Rules:
- Components never call `fetch`. They use the typed hooks in `api/query.ts`, so every path, param and body is checked against the spec at compile time.
- Placeholder data is served by **MSW** handlers resolved in-process inside the client's `fetch` (`getResponse`, no service worker), so the real client code runs unchanged and it works on any host. `VITE_USE_MOCKS=false` turns every placeholder off at once; requests without a handler always reach the real API.
- Zod validates forms (react-hook-form + `zodResolver`) and the env. In development the client can also validate responses against the generated Zod schemas to catch drift.
- `npm run gen:api` regenerates types and Zod schemas from `../docs/openapi/finrisk.yaml`. Generated files are committed so the app builds without the generator.

## 6. Libraries

| Need | Library |
|---|---|
| UI kit | shadcn/ui (Radix primitives, Tailwind 4), lucide-react icons |
| Routing | react-router 7 |
| Server state | @tanstack/react-query |
| Typed API | openapi-typescript (types, run via npx with TypeScript 5), openapi-fetch (client), openapi-react-query (hooks) |
| Validation | zod, @hey-api/openapi-ts (Zod from the spec), react-hook-form, @hookform/resolvers |
| Charts | recharts (via shadcn `chart`) |
| Tables | @tanstack/react-table (via shadcn `data-table`) |
| Placeholder data | msw |

## 7. Order of work (after setup)

1. App shell: sidebar layout, auth pages, route guard, `FreshnessBadge`, `DataNotices`, KPI card.
2. Overview and Accounts (holdings, read-only transaction history).
3. Risk lens tabs.
4. Security detail (overview, fundamentals, intel, holdings).
5. Valuation workbench.
6. Stress and Macro.
7. Assets, Settings, Admin.
