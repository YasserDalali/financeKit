# Plan: holdings editing, account settings, data map, layout (2026-11-28)

The previous plan in this file (portfolio analytics + DCF extras for the old microservices) is done and lives in git history (`0f985a9`).

## What the API has today (checked in `docs/openapi/finrisk.yaml`)

- No endpoint adds, edits or removes a holding. Buy/sell/deposit/withdraw were removed on purpose (commit `4e52422`: "trades come from a brokerage sync").
- No CSV import, no account rename or delete.
- `GET /api/v1/data/status` is "Platform ADMIN only". It returns `resources[]` (resource, layers in waterfall order, storedKeys, staleKeys, lastSuccess) and `budgets[]` (source, used today/month, limits). That is enough for a Sankey of source → resource.
- Search results and holdings carry no `logoUrl`; only the profile does.

## Backend (owned by the "Design system based on SLB style" session)

| # | Change |
|---|--------|
| B1 | `POST /accounts/{id}/holdings` `{symbol, quantity, unitPrice?, date?}` records a BUY at the given price (or that day's close). `DELETE /accounts/{id}/holdings/{symbol}` removes a position. |
| B2 | `POST /accounts/{id}/import` (multipart CSV) and `POST /accounts` accepting an optional CSV. Columns: `date,symbol,side,quantity,price` (side = BUY/SELL). Returns rows imported and per-row errors. |
| B3 | `PATCH /accounts/{id}` (rename) and `DELETE /accounts/{id}`. |
| B4 | `GET /data/status` open to every signed-in user (no secrets in it). |
| B5 | `logoUrl` on search results and on portfolio holdings, so lists show logos without one request per row. |

## Frontend (this session, `web/`)

| # | Change |
|---|--------|
| F1 | Holdings table: "Add holding" button (symbol search, quantity, price, date) and a remove action per row. Uses B1. |
| F2 | New account dialog: optional CSV upload with a column preview and per-row errors before saving. Uses B2. |
| F3 | New page `/accounts/:id/settings` ("Account settings" in the sidebar): name, positions editor (add/remove/edit, CSV import), risk tolerance, delete account. Uses B1–B3. |
| F4 | X-Ray becomes read-only analysis of the selected account: remove the "Working portfolio" editor, Reset, Add position, Export CSV and "Apply to working portfolio". Rebalance ideas keep their "measured after the change" numbers. |
| F5 | Securities: search box centered on the page; logos from B5 for results and popular picks. |
| F6 | Data status for every user: Sankey (source → resource, width = stored items), a data-flow diagram (sources → cache layers → app pages), freshness table, budgets. Uses B4. |
| F7 | Layout pass: fix bento cards whose height is set by a taller neighbour (empty white space), cap over-wide tables, re-check at 1440 / 1024 / 390 px. |

## Order

1. Send B1–B5 to the backend session (one message), then regenerate types when the spec lands.
2. F7, F5 (centering), F6 and F4 don't need new endpoints for their UI: start them right away, on placeholder data where needed.
3. F1, F2, F3 once B1–B3 are in the spec.
4. Typecheck, build, browser check at three widths; report. No commits unless asked.
