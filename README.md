<div align="center">

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/dark/header.png"/><img src="docs/readme/light/header.png" width="100%" alt="FinRisk: portfolio risk and stock valuation on free market data, heavily cached."/></picture>

</div>

<a href="docs/data-sources/caching.md"><img alt="FinRisk: portfolio risk and stock valuation on free market data, heavily cached. An exploded drawing of three layers: frontend on Vercel, backend on Render, data on Prisma Postgres." src="docs/images/readme/hero.png" width="100%"></a>

<p align="center">
  <img alt="Render" src="docs/images/readme/pill-render.png" height="26">
  <img alt="Vercel" src="docs/images/readme/pill-vercel.png" height="26">
  <img alt="Prisma Postgres" src="docs/images/readme/pill-prisma-postgres.png" height="26">
  <img alt="Docker" src="docs/images/readme/pill-docker.png" height="26">
  <img alt="Free data sources" src="docs/images/readme/pill-free-data-sources.png" height="26">
</p>
<p align="center">
  <img alt="Java 21" src="docs/images/readme/pill-java-21.png" height="26">
  <img alt="Spring Boot 3.3" src="docs/images/readme/pill-spring-boot-33.png" height="26">
  <img alt="Maven" src="docs/images/readme/pill-maven.png" height="26">
  <img alt="PostgreSQL" src="docs/images/readme/pill-postgresql.png" height="26">
  <img alt="Flyway" src="docs/images/readme/pill-flyway.png" height="26">
  <img alt="Caffeine" src="docs/images/readme/pill-caffeine.png" height="26">
  <img alt="JUnit 5" src="docs/images/readme/pill-junit-5.png" height="26">
</p>
<p align="center">
  <img alt="React 19" src="docs/images/readme/pill-react-19.png" height="26">
  <img alt="Vite" src="docs/images/readme/pill-vite.png" height="26">
  <img alt="Tailwind CSS 4" src="docs/images/readme/pill-tailwind-css-4.png" height="26">
  <img alt="TypeScript" src="docs/images/readme/pill-typescript.png" height="26">
</p>

## What this is

I built FinRisk for people with a low risk tolerance, and for myself. If a big drop would hurt you, you cannot afford a portfolio where everything falls together, so overlapping holdings and correlated assets are the problem I care about most. Many people think they are diversified because they own ten funds, when three of them hold the same stocks. I wanted to see how much risk my portfolio really carries, and to compare that with how much I am comfortable taking.

You enter your accounts and trades. It then looks at the portfolio in five ways: risk, fundamentals, valuation, stress tests and market intelligence. So you can ask how concentrated you are, how much your holdings overlap and move together, what your ETFs really hold, what a stock is worth, and what a recession would do to you. It gives analysis, not investment advice.

There is only one kind of user, the investor. Your accounts, trades and holdings are private to you. Market data is shared by everyone and stored once, because there is no reason to fetch the same closing price twice.

It is live. The landing page is at [finance-kit-bay.vercel.app](https://finance-kit-bay.vercel.app/). Its **Try Demo** button opens the web app, which runs on Vercel. The API runs on Render at [finrisk-api-08h5.onrender.com](https://finrisk-api-08h5.onrender.com/api/v1/health). Render's free plan sleeps when idle, so the first request after a pause can take up to a minute.

<table>
<tr>
<th width="33%">Landing page</th>
<th width="33%">Overview</th>
<th width="33%">Holdings</th>
</tr>
<tr>
<td><img alt="Landing page hero: the title Know what you own over a blue background with glass cubes." src="docs/images/screens/hero.png" width="100%"></td>
<td><img alt="Overview page: account value against money put in over 12 months, total value, profit and loss, and risk score." src="docs/images/screens/app-overview.png" width="100%"></td>
<td><img alt="Holdings page: account value chart, cash and holdings donut, and the holdings table with an Add holding button." src="docs/images/screens/app-holdings.png" width="100%"></td>
</tr>
<tr>
<th>Risk</th>
<th>Stress test</th>
<th>X-Ray</th>
</tr>
<tr>
<td><img alt="Risk page: the fit between the account's risk and the investor's tolerance, metric by metric, with Within and Above marks." src="docs/images/screens/app-risk.png" width="100%"></td>
<td><img alt="Stress test page: four shock sliders, scenario buttons, the portfolio impact and the impact on each holding." src="docs/images/screens/app-stress.png" width="100%"></td>
<td><img alt="X-Ray page: the largest underlying exposures direct and through funds, and the most redundant fund pairs." src="docs/images/screens/app-xray.png" width="100%"></td>
</tr>
</table>

The landing screenshot is the live site. The app screens come from the web app's placeholder-data mode, which shows a demo investor and made-up holdings. The badge in the top right corner of each screen says so. I have not yet retaken them against a signed-in account with real data.

<img alt="Use-case diagram. The investor uses two packages: portfolio, private to each investor, and the five lenses on shared market data. Data sources serve the lenses." src="docs/images/uml-usecases.png" width="100%">

## The web app

The web app is in [`web/`](web/). It is a React app that reads everything from the API. The API contract, [`docs/openapi/finrisk.yaml`](docs/openapi/finrisk.yaml), is the single source of truth. The app generates its types and its form validation from that file, so a change in the contract shows up as a type error before it shows up as a bug.

Sign-in goes through Clerk. Without a Clerk key, the app falls back to a local email and password login. Your portfolio pages are private. Securities, macro data and data status show shared market data.

| Area | What you can do |
|---|---|
| Overview | See the account's value over 12 months against the money put in, its allocation, its largest holdings, upcoming earnings, and a live S&P 500 heatmap from TradingView. |
| Holdings | Add a holding with a buy price and date, remove one, or upload a CSV of trades. The API checks every row first and lists each bad one. Then **Import N rows** saves the good rows and skips the bad ones. |
| Risk | See the risk score, which holdings add the most volatility, beta and alpha, how holdings move together, drawdown, downside, sector, factor and region exposure, and possible future paths from a Monte Carlo run. |
| Stress test | Move the shock sliders, or pick a scenario, and see the result at once, with the impact on each holding, worst first. |
| X-Ray | See what your funds really hold, and where funds overlap. This page only reads. Change positions in Account settings. |
| Account settings | Rename the account, edit positions, take the risk-tolerance wizard, or delete the account. |
| Securities | Search a symbol. Read its profile, fundamentals, valuation (DCF, dividend discount, Lynch, peers), insiders, filings and fund holdings. |
| Macro | Compare countries on yearly indicators. Read US trade flows, factor returns and recession dates. |
| Data status | See where each number comes from, what is stored, what is out of date and how much of each free quota is used. Two diagrams show the flow. It is open to every signed-in user. |

A new account opens a second step. You add holdings one by one, or upload a CSV. You can also create a test portfolio. It is built from real stored closing prices, not placeholder numbers. A **Connect portfolio** button is there for brokerage sync, but it is disabled. Trades are meant to come from a brokerage, so the API has no buy, sell, deposit or withdraw calls.

The web app shows real data by default. To work on the screens without a backend, set `VITE_USE_MOCKS=true`. Placeholder handlers then answer every request. See the [developer guide](docs/developer-guide.md#run-the-web-app) for setup.

## Sign-in and private data

Every route except register, login and health needs a token. The API accepts two kinds. Its own HS256 token comes from the local email and password login and lasts 12 hours. A Clerk session token is checked against the Clerk key set, which you set with `CLERK_JWKS_URL`. The web app uses Clerk only when `VITE_CLERK_PUBLISHABLE_KEY` is set.

<img alt="Sequence diagram. The browser signs in with Clerk, sends the session token to the API, the API checks the signature, finds or creates the user in Postgres, scopes every account query to that user and returns the data. A fragment shows the local email and password path." src="docs/images/seq-auth.png" width="100%">

On the first call from a new Clerk user, the API creates a row in `users`. It reads the email and name from the token. Without those claims, the user is stored as "Investor" with a placeholder email. You add the claims in the Clerk dashboard, as the [developer guide](docs/developer-guide.md#sign-in-with-clerk) shows. Account lists and creation filter on the signed-in user. Every other account route goes through one helper that filters on the user and answers 404 for an account that is not yours. So another user's account looks like it does not exist.

Two limits to know. Register and login allow 10 requests a minute for each IP, and other calls allow 120 a minute for each token. And the `ADMIN` role is only a label today: no backend code checks it, so nothing is admin-only.

## Holdings and CSV import

The account does not store holdings. It stores trades, in the `transactions` table, and the API works out the holdings each time you ask. It replays the trades in date order into a quantity and an average cost for each symbol. A symbol with a quantity of zero or less is hidden. The price is the latest close, or the last trade price if no source has a close.

<details>
<summary>Sequence diagram: add, import, remove and read (51 steps)</summary>

<img alt="Sequence diagram of four flows: add one holding as a buy, upload a CSV with a dry run and then an import, remove a holding, and read holdings derived from trades. Alternative fragments show unknown symbols, a missing price and rejected files." src="docs/images/seq-holdings.png" width="100%">

</details>

To add one holding, you send a symbol, a quantity, a date and a price. Adding records one buy and leaves cash alone. If you send no price, the API looks up the close on that date, or on the last trading day within seven days before it. If it finds none, it answers 503 and the app asks you to enter the price you paid. An unknown symbol gives 404, and a future date gives 400.

A CSV has the header `date,symbol,side,quantity,price`. The file may have 1 MB and 5,000 rows at most. The first call is a dry run. It checks every row and saves nothing. It reports unknown symbols, future dates, bad numbers, and any sell larger than the quantity held on that date. The second call imports the good rows. The app builds the template file in the browser, so that link makes no API call. To remove a holding, the API deletes all trades of that symbol.

## Risk

The Risk page answers one question: how much risk does this account carry, and is that more than you can stomach? The numbers come from the last 400 calendar days of closes, about one year, against SPY. The risk score is the annual volatility divided by 40 %, capped at 100. The page then shows beta, alpha, correlation, drawdown, downside, which holdings add the most volatility, factor exposure, sector and region, and possible paths from a Monte Carlo run.

<img alt="Class diagram of the risk lens. The data ports feed Ledger and Analytics. RiskController computes each metric with RiskMath. RiskProfileController scores the 15-question wizard and compares the account with the tolerance band. A strip of six steps shows one risk request." src="docs/images/risk.png" width="100%">

The wizard has 15 questions. Six measure capacity: what the account can afford to lose. Nine measure willingness: what you can stomach. Your tolerance is the lower of the two scores, because the cautious part of you should win a disagreement. The tolerance maps to one of five bands, and each band has limits for volatility, drawdown, correlation, fund overlap and concentration. The Fit card compares the account with those limits. Each row reads Within, Near or Above, or a dash when an input is missing. The reasoning and the question list are in [`docs/risk-profile.md`](docs/risk-profile.md).

Two honest limits. The wizard weights and the band limits are starting points that I chose. I have not validated them statistically, and the result is a planning aid, not advice. And every metric replays today's holdings over past prices. It does not know what you held a year ago. Alpha uses a risk-free rate of zero today, because the page sends none.

## Stress test and X-Ray

The stress test asks what a shock would do to your holdings. You move four sliders: the stock market, the ten-year rate, oil and inflation. Or you pick one of six scenarios. Three replay a real period (the COVID crash, the 2022 bear market and the fourth quarter of 2018). Three apply a factor shock. The API picks one method for each holding. A historical scenario uses the holding's own price moves when it has them, and the holding's beta times the SPY move when it does not. A factor shock adds the market move times beta to the rate, oil and inflation moves times a sector sensitivity.

<img alt="Two sheets in one. Top: a sequence diagram for the stress test with the three estimate methods, the six scenarios and the sector sensitivity table. Bottom: the X-Ray call path through Analytics, the fund-holdings fetch from SEC N-PORT and OpenFIGI with a Yahoo fallback, and the look-through records." src="docs/images/lenses.png" width="100%">

X-Ray shows what you own through your funds. For each fund, the API reads its holdings and adds them to your direct positions, so a stock held by three funds shows its true weight. Fund holdings come from SEC N-PORT reports, with the CUSIPs mapped to tickers through OpenFIGI. If the SEC has no report for a fund, Yahoo supplies the top holdings. The overlap between two funds is the sum of the smaller weight over the symbols they share. The page only reads. You change positions in Account settings.

The limits matter here. The sector sensitivities to rates, oil and inflation are fixed numbers in the code, and a comment there calls them a rule of thumb that is not estimated. N-PORT reports reach the public about 60 days after the period ends, so X-Ray shows a fund as it was. Unit investment trusts such as SPY and DIA file no N-PORT, so they fall back to Yahoo, which covers only part of the fund. Funds that no source can resolve are listed as unresolved with a notice.

## Valuation

Valuation answers: what is one share worth? Four models share one module, and that module depends only on the market-data ports, never on a vendor.

<img alt="Class diagram of the valuation lens. ValuationController calls ValuationService, which reads the MarketData port and calls the pure domain models: DcfModel, DdmModel, LynchModel and PeerStats. A table shows what feeds each model, and a numbered flow shows the compare call." src="docs/images/valuation.png" width="100%">

The discounted cash flow (DCF) model projects free cash flow, discounts it, and adds a terminal value. The dividend discount model (DDM) does the same for dividends, with an optional high-growth stage. The Peter Lynch model compares the price with earnings times the growth rate. The peer model ranks one metric against up to 50 peers: P/E, P/B, P/S or EV/EBITDA. It needs at least four peers with a value, and it calls the stock undervalued below the first quartile and overvalued above the third. The compare call runs the peer model and then the DCF, and combines them into one of nine verdicts.

You send the discount rate. The API does not take it from the risk-free rate. Free cash flow is operating cash flow minus capital spending, and the growth rate is the compound growth of diluted earnings over up to five years. When an input is missing or not positive, the call answers 422, and compare is all or nothing: no DCF means no verdict. These models are only as good as the discount rate and the growth you give them.

## What I wanted to practice

The risk questions come first, but this is also a personal project with no money behind it, so almost every decision here is a way of working inside a limit. Free data tiers cap how much I can fetch, and a free database caps how much I can store. I treated those caps as the design problem instead of a nuisance.

- Pulling data from many free sources and deciding, per kind of data, which one to ask first.
- Spending little: 25 calls a day on one source, 500 symbols a month on another, 200k database operations a month.
- Deciding what to cache, what to store, and how stale something may get before I stop trusting it.
- Keeping each user's portfolio private while sharing market data across everyone.
- Keeping the finance code from knowing which vendor supplied a number.
- Using real finance: DCF, dividend discount, Peter Lynch fair value, peer multiples, beta, alpha, drawdown, ETF look-through.
- Clean Java: layers, plain JDBC, validation, paging and rate limiting.
- Reading each source's terms and keeping to them. FRED forbids storing its data, so I never store it.

I left some ideas out on purpose. Geopolitical signals, analyst price targets, growth estimates, supply-chain links and news sentiment all lacked a decent free source, or another signal already answered the question. I would rather ship five lenses that work than eight that lean on shaky data.

## Picking data sources

I started from a list of candidates and graded each one on how deep its history goes, how much it lets me fetch, what it costs and what its terms allow. Then I asked what each source can supply, and where.

<img alt="Table of thirty free data sources with grade, cost, rate, volume, history and terms, and a matrix of nineteen kinds of data. Filled dots are full supply, rings are partial. Dark blue marks the source chosen as first choice, lighter blue the second, lightest blue the third." src="docs/images/ds-supply.png" width="100%">

Think of it as a small linear program. Each source is a yes or no. Its cost is the free tier, so every row costs nothing or is out. Its limits are the rate, volume, history and terms columns, and its supply is the dots on the right. I wanted every kind of data covered by a first choice and a backup, for no money, with the fewest calls and the least risk of a source breaking. The blue dots are my answer: dark blue is first choice, lighter blue is second, lightest is third.

Caching changed how I judged things. I pull the full history once and then only fetch what is new, so a tight daily quota matters less than how deep the history goes and whether the terms let me keep the data. An A grade means official, free, deep and cacheable. An F means I cannot use it.

A few limits still bite. Tiingo's 500 symbols a month caps my price universe. Alpha Vantage's 25 calls a day makes it a slow backfill at best. FRED cannot be stored at all. And SEC's ETF holdings arrive about 60 days late. The full research, with a note on how I checked each fact, is in [`docs/data-sources/inventory.md`](docs/data-sources/inventory.md).

## The waterfall

For each kind of data I try the sources in order until one answers. The diagram shows who ends up answering what. A wider band means that source answers more often. SEC EDGAR does the most work because it covers fundamentals, filings, insiders, institutions and ETF holdings. Everything the other sources do is smaller.

<img alt="Sankey diagram from the five lenses to their nineteen kinds of data to the sources that answer them. Band width is each source's expected share of answers. SEC EDGAR answers most, then Finnhub, Alpaca and US Treasury. Dashed nodes, such as Alpaca, are sources not built yet." src="docs/images/ds-waterfall.png" width="100%">

I did not order the sources by gut feeling. If you must try sources one after another, the cheapest order is highest chance of success divided by cost first (Smith's rule). I estimate the chance from the source's grade and how fully it covers that data, and the cost from its quota pressure, plus a penalty for FRED because every FRED read has to go live. A small script, [`waterfall.py`](docs/data-sources/waterfall.py), computes the order and writes it to [`waterfall.md`](docs/data-sources/waterfall.md). That order is the plan. The backend follows it for the sources it has. It does not have Alpaca, the SEC Form 4, 13F and bulk N-PORT files, BEA, IMF, OECD or Shiller yet, so those links in the diagrams are planned, not built. The order is set in code, in the waterfall of each kind of data.

Two rules keep the answers consistent. A source's answer only counts if every required field is present, and if it is not, the next source runs. And one answer always comes from one source. I never stitch fields from two vendors together, because that is how you end up with a price and a date that disagree.

<img alt="Class diagram. marketdata-api holds five interface ports and a valuation port. marketdata holds MarketDataService, which uses one Waterfall per resource, MarketStore, seven source classes that share an Http helper, and a box of planned sources." src="docs/images/ds-contracts.png" width="100%">

The finance code only sees ports. There are five: prices, reference data, fundamentals, macro and signals. The valuation module also has its own small port, `MarketData`. A class named `PortBackedMarketData` builds it from the five ports. `MarketDataService` implements the five ports with one `Waterfall.get` call for each kind of data, and it lists the sources for that call in order. The sources are plain classes: SEC, Tiingo, Yahoo, Finnhub, Treasury, a class for the macro sources and one for SEC N-PORT. A source that is down is skipped and logged. The waterfall never throws.

Each source class turns its vendor's format into one set of records: closes, profiles, statements and points. The SEC class reads the us-gaap concept names. A small function in `MarketDataService` maps Yahoo's sector names onto the one sector list. So the finance code never sees a vendor name.

Every call to a source goes through one helper, `Http`. It counts the calls for each source per minute, hour, day and month. When a budget is spent, it throws `SourceUnavailableException`, and the waterfall moves to the next source. These counters live in memory and reset when the instance restarts. A restart can spend a quota twice. A code comment says to store the counters if that becomes a problem. The [design note on contracts](docs/data-sources/contracts.md) has the field-by-field mapping I planned. The code follows it for the sources it has.

## Caching and storage

Most financial data does not change once it exists. The close for a past day, or a filed 10-K, will not change. So I keep what I fetch and ask a source again only when my copy is old.

<img alt="The caller asks the waterfall, which reads Caffeine and the market_cache table. A stale row is served at once and refreshed on a pool of two threads. With no usable row, the live sources run in order. A table lists the fresh time and maximum stale age of each kind of data." src="docs/images/ds-caching.png" width="100%">

[`Waterfall.java`](backend/marketdata/src/main/java/com/finrisk/marketdata/store/Waterfall.java) reads in this order:

1. A stored copy inside its fresh time is served as it is.
2. A stored copy past its fresh time, but inside its maximum stale age, is served at once and marked stale. A refresh runs in the background.
3. With no usable copy, the sources run in order. The first complete answer wins and is stored.
4. If every source fails, a stored copy up to its maximum stale age is served, marked stale. Past that age, the answer is empty.

Caffeine, an in-memory cache, sits in front of Postgres. It holds up to 5,000 entries for 5 minutes. Every response says where the data came from, when it was fetched and whether it is stale. A source that throws is skipped and logged. One answer always comes from one source. I never mix fields from two vendors, because that is how a price and a date end up disagreeing.

**Where it is stored.** All shared market data lives in one table, `market_cache`. A row has a resource name, a key, a JSON payload, the source and the fetch time. A second table, `securities`, holds the ticker directory. Each row records its source, so if a vendor changes its terms I can delete just its rows. The [data diagram](#where-the-data-lives) shows both tables.

**How long it stays valid.** Each kind of data has a fresh time and a maximum stale age, set in [`MarketDataService.java`](backend/marketdata/src/main/java/com/finrisk/marketdata/store/MarketDataService.java):

| Data | Fresh for | Served stale up to |
|---|---|---|
| Prices | 1 day | 14 days |
| Risk-free rate, insiders, filings, earnings dates | 1 day | 30 days |
| Statements | 7 days | 1 year |
| Ratings | 7 days | 90 days |
| Peers, Fama-French factors | 30 days | 1 year |
| Fund holdings | 30 days | 180 days |
| Macro series | 30 days | 90 days |
| Country series, trade flows | 30 days | 2 years |
| Profile and sector | 90 days | 1 year |
| Institutional holders | 90 days | 180 days |
| Logos | 1 year | 10 years |
| Recession dates | 180 days | 10 years |

What I am allowed to keep depends on each source's terms:

| Rights | Sources | Rule |
|---|---|---|
| Store and show freely | SEC EDGAR, US Treasury, BLS, BEA, EIA, NY Fed, NBER, OpenFIGI | SEC wants a User-Agent and at most 10 requests a second |
| Store and show, with credit | World Bank, OECD, IMF, Kenneth French, Shiller | cite the source where it is shown |
| Store for personal use | Alpaca, Tiingo, Finnhub, Yahoo, Alpha Vantage, UN Comtrade | keep behind a login |
| Terms unknown | iShares, SPDR and Vanguard holdings files | do not scrape yet |
| Do not store | FRED | live only, never stored, no stale fallback |

The FRED rule is in the code: its policy is `LIVE_ONLY`, so it is never written to `market_cache`. Some sources in this table are not built yet. See [the waterfall](#the-waterfall).

**What the design wanted, and what I built.** The [design note](docs/data-sources/caching.md) goes further than the code. It sorts data into four kinds (immutable, revisable, snapshot, live only), fetches only the rows after the last stored date, and stores raw closes with dividends and splits so adjusted closes are computed on read. I did not build that. A price refresh fetches the whole ten-year window again. A code comment in `MarketDataService` says to move to raw closes when the quotas start to bite. The cost is more calls to Tiingo than the design needs, and a bigger payload per symbol.

I chose Postgres as the store because the history is the expensive part to rebuild, and it has to survive restarts and redeploys. A JSON column is enough for this size, and it keeps the schema to two tables. I did not add Redis because Postgres and Caffeine already cover both jobs.

## Seeding and refreshing

There is no cron job. This demo will not have many visitors, and Render's free instance sleeps when idle, so a scheduler would mostly run for nobody. Work happens when the instance wakes up.

<img alt="A visit wakes the instance. A wake-up thread reloads the ticker directory when it is over a week old, then walks the seed list through the waterfall into market_cache. A request that finds a stale row serves it and queues a refresh on a pool of two threads." src="docs/images/ds-seed.png" width="100%">

When the app starts, [`WakeUpRefresh`](backend/app/src/main/java/com/finrisk/app/WakeUpRefresh.java) runs in a background thread. It refreshes the ticker directory first. Then it walks the seed list, [`seed-universe.txt`](backend/app/src/main/resources/seed-universe.txt), once. The list has 71 symbols, 26 of them funds, and you can edit it. These are the benchmarks, core and sector funds, mega caps and some popular large caps. For each symbol it reads prices and the profile through the waterfall. For a fund it also reads the holdings. For a stock it reads up to ten annual statements.

The walk goes through the same read path as a request. So it only calls a source when the stored copy is past its fresh time. It also counts against each source's call budget, so a source that is out of budget is skipped. The first boot fills everything, and later boots refresh only what is due. Progress is kept per item, because each stored row is its own record. A walk that stops when the instance sleeps carries on at the next wake-up. A request that finds old data gets it at once, marked stale, and a refresh runs behind it on a pool of two threads. That small pool stops refresh work from crowding out real requests.

Some data is not seeded. Macro series, factors, insiders, filings, ratings and institutional holders load the first time someone asks for them. Set `SEED_ON_START=false` to skip the walk. The ticker directory still refreshes. You can also run a one-off seed with `java -jar finrisk.jar --seed`. It walks the same list with more kinds of data, pauses for Finnhub's limit and prints a report.

The price of this design is small. After a long idle period, the first request for data that is not stored yet waits for a live fetch.

## Where the data lives

<img alt="ER diagram of the six database tables in two groups. App tables: users, accounts, transactions and risk_profiles. Market tables: market_cache and securities. Each user has many accounts, and each account has many transactions and one risk profile." src="docs/images/er.png" width="100%">

There are six tables, all created by one Flyway migration, [`V1__init.sql`](backend/app/src/main/resources/db/migration/V1__init.sql). Each user owns accounts. Each account owns trades and at most one risk profile. Money is `NUMERIC(19,4)`. Cash cannot go below zero, and a trade quantity must be above zero. A unique key on the account and an external id stops a synced broker trade from being stored twice. The `symbol` column on a trade has no foreign key to `securities`, so a trade can name a symbol the directory does not list.

Shared market data does not link to any user. `market_cache` has a composite key of the resource and the key, and it stores the JSON payload, the source and the fetch time. The sheet lists the kinds of data it holds.

## Where it runs

<img alt="A browser calls the React frontend on Vercel, which calls the Spring Boot backend on Render. The backend is a stack of five Maven modules: marketdata-api, marketdata, valuation, api and app. It talks to Prisma Postgres over JDBC and to the data sources over HTTP." src="docs/images/ds-infra.png" width="100%">

The frontend is a static React build on Vercel. The backend is one Spring Boot jar on Render, built from five Maven modules. The `api` module generates the controller interfaces and the request and response types from the OpenAPI file. The `marketdata-api` module holds the ports and the shared records. `marketdata` holds the vendor adapters and the cache. `valuation` holds DCF, DDM, Lynch and peer analysis. `app` holds accounts, portfolios, risk, stress tests, sign-in and the startup wiring, and it starts everything. Valuation and the risk code depend only on `marketdata-api`, so they cannot see a vendor.

The database is Prisma Postgres. I do not use the Prisma ORM. The backend talks to it with plain JDBC and Flyway over the direct connection string. The free plan gives 200k database operations a month and 2 GB of storage, and every query counts against that. That is why Caffeine sits in front of reads, inserts are batched and the seed is sized to fit. Plans change, so check [prisma.io/pricing](https://www.prisma.io/pricing) for current limits. Render's free web service also sleeps after a while with no traffic, which is the reason refreshing happens on visits.

Three small files describe the deploy. [`render.yaml`](render.yaml) is a Render Blueprint for the backend. It builds the Docker image and asks you for each secret once. [`web/vercel.json`](web/vercel.json) tells Vercel to build the web app and send every path to `index.html`. The landing page is a second Vercel project. Two settings link the pieces. The backend needs `CORS_ORIGINS` to list the web app's address. The landing page needs `VITE_APP_URL` to point at the web app's login. Secrets such as the database URL and the API keys live in the Render and Vercel dashboards and never in git.

### Memory settings

The free instance has 512 MB of RAM, and the boot walk is the heaviest thing the process does. With the JVM allowed 75% of the container as heap, too little was left for metaspace, thread stacks and the rest, so Render killed the instance for going over 512 MB right after the deploy on 10 December 2026. [`backend/Dockerfile`](backend/Dockerfile) now caps the heap at 55% and metaspace at 160 MB, and sets `ActiveProcessorCount=1` so the JVM sizes its collector and pool threads for the plan's CPU instead of the host's. The cost is a smaller heap and more garbage collection.

To set up, run, deploy and call the services, read the [developer guide](docs/developer-guide.md).
