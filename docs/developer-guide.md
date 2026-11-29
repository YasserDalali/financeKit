# FinRisk developer guide

Two parts. [The current app](#the-current-app) is the Java backend in `backend/`, the web app in `web/` and the landing page in `landing/`. [The earlier services](#the-earlier-services) are two standalone microservices that are still in the repository. They do not call the current app.

---

## The current app

| Part | Stack | Port | Hosted on |
|------|-------|------|-----------|
| [`backend/`](../backend/) | Java 21, Spring Boot 3.3, Maven, PostgreSQL, Flyway | 8080 | Render (Docker) |
| [`web/`](../web/) | React 19, Vite, TypeScript, Tailwind 4, shadcn/ui | 5173 | Vercel |
| [`landing/`](../landing/) | React 19, Vite (no API calls) | Vite default | Vercel |

The API contract is [`docs/openapi/finrisk.yaml`](./openapi/finrisk.yaml). The backend generates its controller interfaces from it, and the web app generates its types from it. Change the file first, then both sides.

### Prerequisites

| Tool | Used by |
|------|---------|
| Docker + Docker Compose | Local Postgres and the backend container |
| JDK 21 + Maven 3.9+ | Backend, when you run it on the host |
| Node.js 20+ | `web/` and `landing/` |

### Run the backend

```bash
cp backend/.env.example backend/.env   # never commit .env
docker compose up -d --build           # Postgres on :55432, API on :8080
curl -sf http://localhost:8080/api/v1/health
```

Only `DATABASE_URL` and `JWT_SECRET` are required in production. Every market data key is optional. Without a key, that data shows as unavailable. If `backend/.env` sets `DATABASE_URL`, it wins over the local Postgres in `docker-compose.yml`. Remove it to use the local database. Set `SEC_USER_AGENT` to your own name and email, because SEC asks for them. `SEED_ON_START=false` skips the starter seed.

To run the API on the host instead, start only the database with `docker compose up -d postgres`, then run the `app` module with Maven from `backend/`. Run the tests with `mvn test` in `backend/`.

### Run the web app

```bash
cd web
cp .env.example .env
npm install
npm run dev        # http://localhost:5173
```

| Variable | Meaning |
|---|---|
| `VITE_API_BASE_URL` | The backend address. Default `http://localhost:8080`. |
| `VITE_USE_MOCKS` | `false` (default) uses the real backend. `true` answers every request with placeholder data, so you can work without a backend. |
| `VITE_CLERK_PUBLISHABLE_KEY` | Clerk key (`pk_...`). Empty means the local email and password login. Put the real key in `web/.env.local`, which git ignores. |
| `VITE_LANDING_URL` | Where a signed-out visitor goes when they open `/`. Used only in a production build. |

Scripts: `npm run gen:api` regenerates the types and the Zod schemas from the spec. `npm run typecheck` checks types. `npm run build` checks types and builds. More notes are in [`web/README.md`](../web/README.md).

### Sign-in with Clerk

Set `CLERK_JWKS_URL` on the backend to `https://<your-clerk-domain>/.well-known/jwks.json`. In the Clerk dashboard, open Sessions, then Customize session token, and add `{"email": "{{user.primary_email_address}}", "name": "{{user.full_name}}"}`. Without that claim, new users are created as "Investor" with a placeholder email. `ADMIN_EMAIL` marks the account that registers with that email as an admin. Today the role is only a label. No backend code checks it, and Data status is open to every signed-in user.

### Deploy

**Backend on Render.** [`render.yaml`](../render.yaml) is a Blueprint. In the Render dashboard choose New, then Blueprint, then pick this repository. Render builds `backend/Dockerfile` with the repository root as the build context. It asks once for every value marked `sync: false`:

- `DATABASE_URL`: the Prisma Postgres direct connection string.
- `CLERK_JWKS_URL`, `SEC_USER_AGENT`, and any of the market data keys you have.
- `CORS_ORIGINS`: the web app's address, for example `https://your-app.vercel.app`. Separate several origins with commas. Without it, the browser blocks the app's calls to the API.

Render generates `JWT_SECRET`. The health check is `/api/v1/health`. Render's free plan sleeps when idle, so the first request after a pause is slow. A change to `CORS_ORIGINS` needs a redeploy.

**Web app on Vercel.** Import the repository and set the root directory to `web`. [`web/vercel.json`](../web/vercel.json) sets the build and sends every path to `index.html`. Set `VITE_API_BASE_URL` to the Render address and `VITE_CLERK_PUBLISHABLE_KEY` to your Clerk key. Vite reads these at build time, so redeploy after you change them.

**Landing page on Vercel.** This is a second project with the root directory `landing`. Set `VITE_APP_URL` to the web app's login address, for example `https://your-app.vercel.app/login`. The Try Demo buttons use it. Without it they point at `http://localhost:5173/login`.

**Order.** Deploy the backend first, then the web app with the backend address, then add the web app's address to `CORS_ORIGINS` and redeploy the backend. Last, set `VITE_APP_URL` on the landing page.

Never commit `.env` files, API keys or the Clerk secret.

### Call the API

Every route is under `/api/v1`. Every route except register, login and health needs a token. Send it as `Authorization: Bearer <token>`. Login returns it in the `token` field. The local login works without Clerk:

```bash
BASE=http://localhost:8080/api/v1
curl -s -X POST "$BASE/auth/register" -H 'Content-Type: application/json' \
  -d '{"email":"you@example.com","password":"a-long-password","displayName":"You"}'
curl -s -X POST "$BASE/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"you@example.com","password":"a-long-password"}'
```

[`docs/api-demo.html`](./api-demo.html) is a page that calls the API from the browser. The full list of routes is in the OpenAPI file. Related notes: [data sources](./data-sources/inventory.md), [caching](./data-sources/caching.md) and the [risk-tolerance wizard](./risk-profile.md).

---

## The earlier services

<!-- Moved word for word from the old README.md (master, 1d72794). Only the relative link paths changed, so they work from docs/. -->

A collection of financial microservices for portfolio risk and sector valuation.

| Service | Stack | Default port | OpenAPI |
|---------|-------|--------------|---------|
| [risk-management-ms](../risk-management-ms/) | Spring Boot 3, SQL Server | **8080** (host) / **18080** (Docker) | [`openapi.json`](../risk-management-ms/openapi.json) |
| [sector-valuation-ms](../sector-valuation-ms/) | Node.js, Express, Redis | **3000** | — |

Central copies of the API specs live in [`docs/openapi/`](./openapi/).

---

## Prerequisites

| Tool | Used by |
|------|---------|
| Docker + Docker Compose | FinRisk (SQL Server + API container) |
| JDK 21 + Maven 3.9+ | FinRisk (local JVM / tests) |
| Node.js 20+ | Sector valuation |
| Redis | Sector valuation (peer-data cache) |

---

## Development

### FinRisk API (`risk-management-ms`)

Investment portfolio API: users, accounts, assets, trades, holdings, P&L, risk score, beta, sector exposure, and diversification.

**1. Configure environment**

```bash
cd risk-management-ms
cp .env.example .env
# Edit .env — set SA_PASSWORD (strong password) and optional FMP_API_KEY
set -a && source .env && set +a
```

**2. Start SQL Server + API (recommended)**

```bash
make up
# Equivalent: docker compose up -d --build
```

The API is exposed on **http://localhost:18080** (host port mapped from container `:8080`).

**3. Run migrations and seed (first time or after wiping the DB volume)**

```bash
bash db/scripts/apply-migrations.sh FinRiskDB
bash db/scripts/seed.sh FinRiskDB
```

**4. Verify**

```bash
curl -sf http://localhost:18080/actuator/health
curl -sf "http://localhost:18080/api/v1/users?page=0&size=2"
```

**Alternative: SQL Server in Docker, API on the host**

```bash
make dev          # starts sqlserver only
mvn spring-boot:run   # API on http://localhost:8080
```

Stop the `risk-management-api` container first if port 8080 is already taken.

**Makefile shortcuts**

```bash
make dev     # SQL Server only
make up      # SQL Server + API (:18080)
make test    # mvn test
make verify  # mvn test + integration tests
make e2e     # full e2e script (migrations, tests, Docker, happy-path)
```

More detail: [`risk-management-ms/README.md`](../risk-management-ms/README.md)

---

### Sector Valuation (`sector-valuation-ms`)

Peer comparison, DCF valuation, and combined analyze/compare endpoints backed by FinancialModelingPrep (FMP) and Redis caching.

**1. Start Redis**

```bash
docker run -d --name sector-redis -p 6379:6379 redis:7-alpine
```

**2. Configure environment**

```bash
cd sector-valuation-ms
cp .env.example .env
# Set FMP_API_KEY (required for live market data)
```

**3. Install and run**

```bash
npm install
npm run dev    # hot reload via node --watch
# or: npm start
```

**4. Verify**

```bash
curl -sf http://localhost:3000/health
```

---

## Production build and deploy

### FinRisk API

**Build the JAR and Docker image**

```bash
cd risk-management-ms
set -a && source .env && set +a

mvn -B -DskipTests package
docker compose build risk-management-api
```

**Run the stack**

```bash
docker compose up -d
```

Set production values in `.env`:

- `SA_PASSWORD` — SQL Server SA password
- `FMP_API_KEY` — market data sync (optional but needed for price sync endpoints)

Apply migrations against the production database before serving traffic:

```bash
bash db/scripts/apply-migrations.sh FinRiskDB
```

The container listens on **8080** internally; map it with `ports` in `docker-compose.yml` (default host mapping **18080**).

---

### Sector Valuation

No Dockerfile is included. Deploy as a standard Node.js service:

```bash
cd sector-valuation-ms
npm ci --omit=dev
export FMP_API_KEY=...
export REDIS_URL=redis://your-redis-host:6379
export PORT=3000
node src/server.js
```

Run behind a reverse proxy (nginx, ALB, etc.) and use a managed Redis instance for the peer cache.

---

## How to use

### FinRisk — typical workflow

All endpoints are under `/api/v1`. Currency is always USD. No authentication is enforced in this project.

```bash
BASE=http://localhost:18080/api/v1

# 1. Create a user
curl -s -X POST "$BASE/users" \
  -H 'Content-Type: application/json' \
  -d '{"fullName":"Jane Doe","email":"jane@example.com"}'

# 2. Create an investment account
curl -s -X POST "$BASE/accounts" \
  -H 'Content-Type: application/json' \
  -d '{"userId":1,"accountName":"Growth","initialDeposit":10000}'

# 3. List assets and buy
curl -s "$BASE/assets?symbol=AAPL"
curl -s -X POST "$BASE/transactions/buy" \
  -H 'Content-Type: application/json' \
  -d '{"accountId":1,"assetId":1,"quantity":10,"unitPrice":150}'

# 4. Portfolio analytics
curl -s "$BASE/accounts/1/portfolio"
curl -s "$BASE/accounts/1/profit-loss"
curl -s "$BASE/accounts/1/risk"
curl -s "$BASE/accounts/1/beta"
curl -s "$BASE/accounts/1/sector-exposure"
curl -s "$BASE/accounts/1/diversification"
```

After seeding (`bash db/scripts/seed.sh FinRiskDB`), account **1** has sample holdings you can query immediately.

Postman collections: `risk-management-ms/postman/`

---

### Sector Valuation — analyze a metric vs peers

```bash
BASE=http://localhost:3000

# Compare a ticker's P/E to sector peers
curl -s -X POST "$BASE/api/analyze" \
  -H 'Content-Type: application/json' \
  -d '{"ticker":"AAPL","metric":"PE"}'

# DCF valuation (fcf/shares optional — fetched from FMP when omitted)
curl -s -X POST "$BASE/api/dcf" \
  -H 'Content-Type: application/json' \
  -d '{
    "ticker": "AAPL",
    "discountRate": 0.10,
    "terminalGrowthRate": 0.03,
    "projectionYears": 10
  }'

# Combined peer + DCF comparison
curl -s -X POST "$BASE/api/compare" \
  -H 'Content-Type: application/json' \
  -d '{
    "ticker": "AAPL",
    "metric": "PE",
    "discountRate": 0.10,
    "terminalGrowthRate": 0.03
  }'
```

Supported metrics: `PE`, `PB`, `EV_EBITDA`, `PS`.

---

## Testing

```bash
# FinRisk
cd risk-management-ms && mvn test

# Sector valuation
cd sector-valuation-ms && npm test
```

---

## Project layout

```
financeKit/
├── docs/openapi/           # OpenAPI JSON exports
├── risk-management-ms/     # FinRisk portfolio API
└── sector-valuation-ms/    # Sector peer / DCF API
```

Each service is independently deployable. They share the FMP API key pattern but do not call each other at runtime.
