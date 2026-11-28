import { http, HttpResponse, type DefaultBodyType } from 'msw'
import type { Schema } from '@/api/types'
import * as A from './data/accounts'
import * as R from './data/research'
import * as M from './data/macro'
import * as V from './data/valuation'
import * as S from './data/admin'
import * as X from './data/xray'
import * as P from './data/riskProfile'
import { createSample } from './data/sample'
import * as E from './data/editing'
import { accounts, me } from './data/fixtures'

// Placeholder responses typed against the OpenAPI contract. '*' matches any base URL.
const api = (p: string) => `*/api/v1${p}`
const json = <T extends DefaultBodyType>(body: T, status = 200) => HttpResponse.json(body, { status })
const q = (url: string, key: string) => new URL(url).searchParams.get(key)
const id = (v: unknown) => Number(v)
const token = (): Schema<'TokenResponse'> => ({ token: 'placeholder-token', expiresAt: new Date(Date.now() + 12 * 3600e3).toISOString(), user: me })

export const handlers = [
  http.get(api('/health'), () => json<Schema<'HealthResponse'>>({ status: 'UP', database: 'UP' })),
  http.post(api('/auth/login'), () => json(token())),
  http.post(api('/auth/register'), () => json(token(), 201)),
  http.get(api('/me'), () => json(me)),

  // Portfolio
  http.get(api('/accounts'), () => json<Schema<'PageOfAccounts'>>({ content: accounts, page: 0, size: 20, totalElements: accounts.length, totalPages: 1, first: true, last: true })),
  http.post(api('/accounts/sample'), () => json(createSample(), 201)),
  http.post(api('/accounts'), async ({ request }) => {
    const b = (await request.json()) as Schema<'AccountCreateRequest'>
    const account: Schema<'AccountResponse'> = { id: Math.max(0, ...accounts.map((x) => x.id)) + 1, userId: 1, accountName: b.accountName, cashBalance: b.initialDeposit ?? 0, currency: 'USD', createdAt: new Date().toISOString() }
    accounts.push(account)
    return json(account, 201)
  }),
  http.get(api('/accounts/:id'), ({ params }) => {
    const a = accounts.find((x) => x.id === id(params.id))
    return a ? json(a) : json<Schema<'Error'>>({ code: 'NOT_FOUND', message: 'Account not found' }, 404)
  }),
  http.patch(api('/accounts/:id'), async ({ params, request }) => {
    const a = E.renameAccount(id(params.id), ((await request.json()) as Schema<'AccountUpdateRequest'>).accountName)
    return a ? json(a) : json<Schema<'Error'>>({ code: 'NOT_FOUND', message: 'Account not found' }, 404)
  }),
  http.delete(api('/accounts/:id'), ({ params }) => E.deleteAccount(id(params.id)) ? new HttpResponse(null, { status: 204 }) : json<Schema<'Error'>>({ code: 'NOT_FOUND', message: 'Account not found' }, 404)),
  http.post(api('/accounts/:id/holdings'), async ({ params, request }) => json(E.addHolding(id(params.id), (await request.json()) as Schema<'HoldingCreateRequest'>), 201)),
  http.delete(api('/accounts/:id/holdings/:symbol'), ({ params }) => { E.removeHolding(id(params.id), String(params.symbol)); return new HttpResponse(null, { status: 204 }) }),
  http.post(api('/accounts/:id/import'), async ({ params, request }) => {
    const file = (await request.formData()).get('file')
    if (!(file instanceof File)) return json<Schema<'Error'>>({ code: 'VALIDATION_ERROR', message: 'Attach a CSV file as "file".' }, 400)
    return json(E.importCsv(id(params.id), await file.text(), q(request.url, 'dryRun') === 'true'))
  }),
  http.get(api('/accounts/:id/transactions'), ({ params, request }) => json(A.transactions(id(params.id), Number(q(request.url, 'page') ?? 0), Number(q(request.url, 'size') ?? 10)))),
  http.get(api('/accounts/:id/portfolio'), ({ params }) => { const p = A.portfolio(id(params.id)); return json({ ...p, holdings: p.holdings.map((h) => ({ ...h, logoUrl: R.logoFor(h.symbol) })) }) }),
  http.get(api('/accounts/:id/profit-loss'), ({ params }) => json(A.profitLoss(id(params.id)))),
  http.get(api('/accounts/:id/value-history'), ({ params }) => json(A.valueHistory(id(params.id)))),

  // Risk lens
  http.get(api('/accounts/:id/risk'), ({ params }) => json(A.risk(id(params.id)))),
  http.get(api('/accounts/:id/beta'), ({ params }) => json(A.beta(id(params.id)))),
  http.get(api('/accounts/:id/alpha'), ({ params }) => json(A.alpha(id(params.id)))),
  http.get(api('/accounts/:id/correlation'), ({ params }) => json(A.correlation(id(params.id)))),
  http.get(api('/accounts/:id/drawdown'), ({ params }) => json(A.drawdown(id(params.id)))),
  http.get(api('/accounts/:id/downside'), ({ params }) => json(A.downside(id(params.id)))),
  http.get(api('/accounts/:id/sector-exposure'), ({ params }) => json(A.sectorExposure(id(params.id)))),
  http.get(api('/accounts/:id/diversification'), ({ params }) => json(A.diversification(id(params.id)))),
  http.get(api('/accounts/:id/etf-look-through'), ({ params }) => json(A.lookThrough(id(params.id)))),
  http.get(api('/accounts/:id/etf-overlap'), ({ params }) => json(A.overlap(id(params.id)))),

  http.get(api('/accounts/:id/factor-exposure'), ({ params }) => json(A.factorExposure(id(params.id)))),
  http.get(api('/accounts/:id/geography'), ({ params }) => json(A.geography(id(params.id)))),
  http.get(api('/accounts/:id/monte-carlo'), ({ params, request }) => json(A.monteCarlo(id(params.id), Number(q(request.url, 'horizonDays') ?? 252), Number(q(request.url, 'paths') ?? 5000)))),

  http.get(api('/accounts/:id/risk-contributions'), ({ params }) => json(X.riskContributions(id(params.id)))),
  http.get(api('/accounts/:id/costs'), ({ params, request }) => json(X.accountCosts(id(params.id), Number(q(request.url, 'taxRate') ?? 0.15)))),
  http.post(api('/portfolios/analyze'), async ({ request }) => json(X.analyze((await request.json()) as Schema<'PortfolioAnalysisRequest'>))),

  // Risk profile (docs/risk-profile.md)
  http.get(api('/risk-profile/questionnaire'), () => json(P.QUESTIONNAIRE)),
  http.get(api('/accounts/:id/risk-profile'), ({ params }) => {
    const p = P.getProfile(id(params.id))
    return p ? json(p) : json<Schema<'Error'>>({ code: 'NOT_FOUND', message: 'No risk profile for this account yet.' }, 404)
  }),
  http.put(api('/accounts/:id/risk-profile'), async ({ params, request }) => {
    try { return json(P.saveProfile(P.score(id(params.id), (await request.json()) as Schema<'RiskProfileRequest'>))) }
    catch (e) { return json<Schema<'Error'>>({ code: 'VALIDATION_ERROR', message: e instanceof Error ? `Missing or invalid answer: ${e.message}` : 'Invalid answers' }, 400) }
  }),
  http.get(api('/accounts/:id/risk-fit'), ({ params }) => {
    const f = P.fit(id(params.id))
    return f ? json(f) : json<Schema<'Error'>>({ code: 'NOT_FOUND', message: 'No risk profile for this account yet.' }, 404)
  }),

  // Stress and signals
  http.get(api('/stress/scenarios'), () => json(A.SCENARIOS)),
  http.post(api('/accounts/:id/stress'), async ({ params, request }) => {
    const b = (await request.json()) as { scenarioId?: string; shocks?: Schema<'FactorShocks'> }
    return json(A.stress(id(params.id), b.scenarioId ?? 'custom', b.shocks))
  }),
  http.get(api('/accounts/:id/signals'), ({ params }) => json(A.signals(id(params.id)))),

  // Ticker search (the real backend searches every US-listed stock and ETF in memory)
  http.get(api('/securities/search'), ({ request }) => { const r = R.search(q(request.url, 'q') ?? '', Number(q(request.url, 'limit') ?? 10)); return json({ ...r, results: r.results.map((x) => ({ ...x, logoUrl: R.logoFor(x.symbol) })) }) }),

  // Market and fundamentals
  http.get(api('/market/rates/risk-free'), () => json(R.riskFree())),
  http.get(api('/market/funds/:symbol/profile'), ({ params }) => json(X.fundProfile(String(params.symbol)))),
  http.get(api('/market/:symbol/pe-history'), ({ params }) => json(R.peHistory(String(params.symbol)))),
  http.get(api('/market/funds/:symbol/holdings'), ({ params }) => json(R.fundHoldings(String(params.symbol)))),
  http.get(api('/market/:symbol/prices'), ({ params, request }) => json(R.priceSeries(String(params.symbol), q(request.url, 'from'), q(request.url, 'to')))),
  http.get(api('/market/:symbol/profile'), ({ params }) => json(R.profile(String(params.symbol)))),
  http.get(api('/market/:symbol/peers'), ({ params }) => json(R.peers(String(params.symbol)))),
  http.get(api('/fundamentals/:symbol/statements'), ({ params, request }) =>
    json(R.statements(String(params.symbol), (q(request.url, 'period') as 'ANNUAL' | 'QUARTER') ?? 'ANNUAL', Number(q(request.url, 'years') ?? 5)))),
  http.get(api('/fundamentals/:symbol/ratios'), ({ params }) => json(R.ratios(String(params.symbol)))),

  // Intel
  http.get(api('/intel/:symbol/insiders'), ({ params }) => json(R.insiders(String(params.symbol)))),
  http.get(api('/intel/:symbol/institutional'), ({ params }) => json(R.institutional(String(params.symbol)))),
  http.get(api('/intel/:symbol/filings'), ({ params }) => json(R.filings(String(params.symbol)))),
  http.get(api('/intel/:symbol/recommendations'), ({ params }) => json(R.recommendations(String(params.symbol)))),
  http.get(api('/intel/:symbol/next-earnings'), ({ params }) => json(R.nextEarnings(String(params.symbol)))),

  // Valuation
  http.post(api('/valuation/dcf'), async ({ request }) => json(V.dcf((await request.json()) as Schema<'DcfRequest'>))),
  http.post(api('/valuation/ddm'), async ({ request }) => json(V.ddm((await request.json()) as Schema<'DdmRequest'>))),
  http.post(api('/valuation/lynch'), async ({ request }) => json(V.lynch((await request.json()) as Schema<'LynchRequest'>))),
  http.post(api('/valuation/analyze'), async ({ request }) => json(V.analyze((await request.json()) as Schema<'AnalyzeRequest'>))),
  http.post(api('/valuation/compare'), async ({ request }) => json(V.compare((await request.json()) as Schema<'CompareRequest'>))),

  // Macro
  http.get(api('/macro/series/:seriesId'), ({ params }) => json(M.series(String(params.seriesId)))),
  http.get(api('/macro/countries/:iso3/:indicator'), ({ params }) => json(M.country(String(params.indicator), String(params.iso3)))),
  http.get(api('/macro/factors'), () => json(M.factors())),
  http.get(api('/macro/recessions'), () => json(M.recessions())),
  http.get(api('/macro/trade'), ({ request }) => json(M.trade(q(request.url, 'reporter') ?? 'USA', q(request.url, 'partner') ?? 'CHN', Number(q(request.url, 'year') ?? 2025)))),

  // Admin
  http.get(api('/data/status'), () => json(S.dataStatus())),
]
