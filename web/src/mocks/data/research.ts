import type { Schema } from '@/api/types'
import { freshness } from './fixtures'
import { etfTop } from './accounts'
import { lastClose, prices, rnd, sec, SECURITIES } from './universe'

const today = () => new Date().toISOString().slice(0, 10)

export const priceSeries = (symbol: string, from?: string | null, to?: string | null): Schema<'PriceSeriesResponse'> => ({
  symbol: symbol.toUpperCase(),
  points: prices(symbol).filter((p) => (!from || p.date >= from) && (!to || p.date <= to)),
  freshness: freshness('tiingo'),
})

// Placeholder logos: inline SVG data URIs so the demo works offline. KO points at a missing file (exercises the letter-badge fallback);
// everything else, including funds and unknown tickers, has no logo (null) like the real API for funds and logo-less companies.
const logo = (bg: string, text: string) => `data:image/svg+xml;utf8,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" fill="${bg}"/><text x="32" y="43" font-family="Arial" font-size="30" font-weight="700" text-anchor="middle" fill="#fff">${text}</text></svg>`)}`
const LOGOS: Record<string, string> = {
  AAPL: logo('#111827', 'A'), MSFT: logo('#0067b8', 'M'), NVDA: logo('#76b900', 'N'), JPM: logo('#117aca', 'J'), XOM: logo('#e11d48', 'X'),
  KO: '/logos/ko-missing.png',
}
export const logoFor = (symbol: string) => LOGOS[symbol.toUpperCase()] ?? null

export const profile = (symbol: string): Schema<'ProfileResponse'> => {
  const s = sec(symbol)
  return { symbol: s.symbol, name: s.name, sector: s.sector, type: s.type === 'ETF' ? 'FUND' : 'STOCK', industry: s.industry, domicile: s.type === 'ETF' ? null : 'USA', logoUrl: s.type === 'ETF' ? null : logoFor(s.symbol), freshness: freshness('sec') }
}

export const peers = (symbol: string): Schema<'PeersResponse'> => {
  const s = sec(symbol)
  const list = SECURITIES.filter((x) => x.symbol !== s.symbol && x.type === 'STOCK').slice(0, 6)
  return { symbol: s.symbol, peers: list.map((x) => ({ symbol: x.symbol, companyName: x.name })), freshness: freshness('finnhub') }
}

export const fundHoldings = (symbol: string): Schema<'FundHoldingsResponse'> => {
  const top = etfTop(symbol).length ? etfTop(symbol) : [['AAPL', 0.06], ['MSFT', 0.055], ['NVDA', 0.05], ['AMZN', 0.03]] as [string, number][]
  const rest = Array.from({ length: 14 }, (_, i) => [`HLD${i + 1}`, 0.012 - i * 0.0005] as [string, number])
  const holdings = [...top, ...rest].map(([s, w]) => ({ symbol: s, name: sec(s).name, weight: w }))
  return { fund: symbol.toUpperCase(), asOf: '2026-09-30', coverage: holdings.reduce((t, h) => t + h.weight, 0), holdings, freshness: { ...freshness('sec'), stale: true } }
}

export const riskFree = (): Schema<'RateSeriesResponse'> => ({
  tenor: 'M3', points: prices('SPY').slice(-260).map((p, i) => ({ date: p.date, rate: 0.0525 - i * 0.00003 })), freshness: freshness('treasury'),
})

export function statements(symbol: string, period: 'ANNUAL' | 'QUARTER' = 'ANNUAL', years = 5): Schema<'StatementsResponse'> {
  const r = rnd(`st${symbol}`), n = period === 'ANNUAL' ? years : years * 4, base = 50e9 * (0.5 + r())
  const statementsList = Array.from({ length: n }, (_, k) => {
    const i = n - 1 - k, g = Math.pow(1.08, i) * (period === 'QUARTER' ? 0.25 : 1)
    const end = new Date(); end.setMonth(end.getMonth() - (period === 'ANNUAL' ? 12 * k + 3 : 3 * k + 1), 0)
    const revenue = base * g, gross = revenue * 0.44, op = revenue * (0.26 + r() * 0.04), net = op * 0.82
    return { periodEnd: end.toISOString().slice(0, 10), periodType: period, filed: end.toISOString().slice(0, 10),
      items: { REVENUE: revenue, GROSS_PROFIT: gross, OPERATING_INCOME: op, NET_INCOME: net, DEPRECIATION: revenue * 0.03, OPERATING_CASH_FLOW: net * 1.15, CAPEX: revenue * 0.04,
        TOTAL_ASSETS: revenue * 1.4, TOTAL_LIABILITIES: revenue * 0.8, EQUITY: revenue * 0.6, CASH: revenue * 0.2, TOTAL_DEBT: revenue * 0.3, CURRENT_ASSETS: revenue * 0.5,
        CURRENT_LIABILITIES: revenue * 0.35, EPS_DILUTED: net / 15e9, SHARES_DILUTED: 15e9 } }
  }).reverse()
  return { symbol: symbol.toUpperCase(), periodType: period, statements: statementsList, freshness: freshness('sec') }
}

export function ratios(symbol: string): Schema<'RatiosResponse'> {
  const s = statements(symbol).statements.at(-1)!.items as Record<string, number>, price = lastClose(symbol), cap = price * s.SHARES_DILUTED
  return { symbol: symbol.toUpperCase(), asOf: today(),
    grossMargin: s.GROSS_PROFIT / s.REVENUE, operatingMargin: s.OPERATING_INCOME / s.REVENUE, netMargin: s.NET_INCOME / s.REVENUE,
    roe: s.NET_INCOME / s.EQUITY, roa: s.NET_INCOME / s.TOTAL_ASSETS, currentRatio: s.CURRENT_ASSETS / s.CURRENT_LIABILITIES,
    debtToEquity: s.TOTAL_DEBT / s.EQUITY, fcfMargin: (s.OPERATING_CASH_FLOW - s.CAPEX) / s.REVENUE, interestCoverage: null,
    peTtm: price / s.EPS_DILUTED, psTtm: cap / s.REVENUE, evToEbitda: (cap + s.TOTAL_DEBT - s.CASH) / (s.OPERATING_INCOME + s.DEPRECIATION),
    freshness: freshness('sec'), dataNotices: [{ symbol: symbol.toUpperCase(), resource: 'statements', source: 'sec', fetchedAt: null, stale: false, missing: true }] }
}

const NAMES = ['T. Cook', 'L. Maestri', 'J. Williams', 'D. O’Brien', 'K. Adams', 'A. Levinson']
export function insiders(symbol: string): Schema<'InsidersResponse'> {
  const r = rnd(`ins${symbol}`), price = lastClose(symbol)
  const trades = Array.from({ length: 18 }, (_, i) => {
    const buy = r() > 0.7, shares = Math.round(1000 + r() * 30000)
    return { insider: NAMES[i % NAMES.length], date: new Date(Date.now() - (i * 11 + 2) * 864e5).toISOString().slice(0, 10), code: buy ? 'P' : 'S', shares, acquired: buy,
      price: +(price * (0.9 + r() * 0.15)).toFixed(2), sharesAfter: Math.round(shares * (3 + r() * 20)), role: i % 3 === 0 ? 'Director' : 'Officer' }
  })
  const net = trades.filter((t) => Date.now() - Date.parse(t.date) < 90 * 864e5).reduce((a, t) => a + (t.acquired ? t.shares : -t.shares), 0)
  return { symbol: symbol.toUpperCase(), trades, netShares90d: net, freshness: freshness('sec') }
}

const FUNDS = ['Vanguard Group', 'BlackRock', 'State Street', 'Fidelity', 'Geode Capital', 'Morgan Stanley', 'JPMorgan', 'Northern Trust', 'Norges Bank', 'T. Rowe Price']
export const institutional = (symbol: string): Schema<'InstitutionalResponse'> => {
  const r = rnd(`inst${symbol}`)
  return { symbol: symbol.toUpperCase(), holders: FUNDS.map((holder, i) => {
    const shares = Math.round((1.3e9 / (i + 1)) * (0.6 + r() * 0.4))
    return { holder, shares, reportDate: '2026-09-30', valueUsd: shares * lastClose(symbol), changeShares: Math.round(shares * (r() - 0.45) * 0.08) }
  }), freshness: freshness('sec') }
}

export const filings = (symbol: string): Schema<'FilingsResponse'> => ({
  symbol: symbol.toUpperCase(),
  filings: ['10-Q', '8-K', '10-Q', '8-K', '10-K', '10-Q', '8-K', '10-Q'].map((form, i) => {
    const d = new Date(Date.now() - (i * 45 + 5) * 864e5).toISOString().slice(0, 10)
    return { form, filed: d, accession: `0000320193-26-0000${40 - i}`, url: null, periodOfReport: form === '8-K' ? null : d }
  }),
  freshness: freshness('sec'),
})

export const recommendations = (symbol: string): Schema<'RecommendationsResponse'> => {
  const r = rnd(`rec${symbol}`)
  return { symbol: symbol.toUpperCase(), trends: Array.from({ length: 6 }, (_, i) => {
    const d = new Date(); d.setMonth(d.getMonth() - (5 - i))
    return { month: d.toISOString().slice(0, 7), strongBuy: 8 + Math.round(r() * 6), buy: 16 + Math.round(r() * 8), hold: 8 + Math.round(r() * 6), sell: Math.round(r() * 3), strongSell: Math.round(r() * 1) }
  }), freshness: freshness('finnhub') }
}

export const nextEarnings = (symbol: string): Schema<'NextEarningsResponse'> => ({
  symbol: symbol.toUpperCase(), date: new Date(Date.now() + 19 * 864e5).toISOString().slice(0, 10), timing: 'amc', freshness: freshness('yahoo'),
})

export const SP_SECTORS: [Schema<'Sector'>, string[]][] = [
  ['INFORMATION_TECHNOLOGY', ['AAPL', 'MSFT', 'NVDA', 'AVGO', 'ORCL', 'CRM', 'AMD', 'ADBE', 'CSCO', 'ACN', 'INTC', 'QCOM', 'TXN', 'IBM', 'NOW', 'AMAT']],
  ['COMMUNICATION', ['GOOGL', 'META', 'NFLX', 'DIS', 'TMUS', 'VZ', 'T', 'CMCSA']],
  ['CONSUMER_DISCRETIONARY', ['AMZN', 'TSLA', 'HD', 'MCD', 'LOW', 'BKNG', 'NKE', 'SBUX', 'TJX']],
  ['FINANCIALS', ['BRK.B', 'JPM', 'V', 'MA', 'BAC', 'WFC', 'GS', 'MS', 'AXP', 'BLK', 'C', 'SCHW']],
  ['HEALTH_CARE', ['LLY', 'UNH', 'JNJ', 'ABBV', 'MRK', 'TMO', 'ABT', 'PFE', 'DHR', 'AMGN', 'ISRG']],
  ['INDUSTRIALS', ['GE', 'CAT', 'RTX', 'UNP', 'HON', 'BA', 'DE', 'LMT', 'UPS']],
  ['CONSUMER_STAPLES', ['WMT', 'PG', 'COST', 'KO', 'PEP', 'PM', 'MDLZ']],
  ['ENERGY', ['XOM', 'CVX', 'COP', 'EOG', 'SLB']],
  ['UTILITIES', ['NEE', 'SO', 'DUK', 'CEG']],
  ['REAL_ESTATE', ['PLD', 'AMT', 'EQIX', 'WELL']],
  ['MATERIALS', ['LIN', 'SHW', 'APD', 'FCX']],
]
export function peHistory(symbol: string): Schema<'PeHistoryResponse'> {
  const pts = prices(symbol).filter((_, i, a) => i === a.length - 1 || a[i + 1].date.slice(0, 7) !== a[i].date.slice(0, 7))
  const r = rnd(`pe${symbol}`), base = pts[0].close / (18 + r() * 10)
  return { symbol: symbol.toUpperCase(), points: pts.map((p, i) => { const eps = base * Math.pow(1.01, i); return { date: p.date, price: p.close, epsTtm: +eps.toFixed(2), pe: +(p.close / eps).toFixed(1) } }), freshness: freshness('sec') }
}

// Ranking as the backend documents: exact ticker, ticker prefix, a name word starting with the query, then contains; seeded first within a rank.
const DIRECTORY: [string, string, 'STOCK' | 'FUND', string][] = [
  ...SECURITIES.map((s) => [s.symbol, s.name, s.type === 'ETF' ? 'FUND' : 'STOCK', s.type === 'ETF' ? 'NYSE Arca' : 'NASDAQ'] as [string, string, 'STOCK' | 'FUND', string]),
  ['AMZN', 'Amazon.com Inc.', 'STOCK', 'NASDAQ'], ['GOOGL', 'Alphabet Inc. Class A', 'STOCK', 'NASDAQ'], ['META', 'Meta Platforms Inc.', 'STOCK', 'NASDAQ'],
  ['NVDA', 'NVIDIA Corporation', 'STOCK', 'NASDAQ'], ['NVO', 'Novo Nordisk A/S', 'STOCK', 'NYSE'], ['NVR', 'NVR Inc.', 'STOCK', 'NYSE'], ['TSLA', 'Tesla Inc.', 'STOCK', 'NASDAQ'],
  ['AMD', 'Advanced Micro Devices Inc.', 'STOCK', 'NASDAQ'], ['VTI', 'Vanguard Total Stock Market ETF', 'FUND', 'NYSE Arca'], ['VOO', 'Vanguard S&P 500 ETF', 'FUND', 'NYSE Arca'],
  ['AGG', 'iShares Core US Aggregate Bond ETF', 'FUND', 'NYSE Arca'], ['XLK', 'Technology Select Sector SPDR Fund', 'FUND', 'NYSE Arca'],
]
const SEEDED = new Set(SECURITIES.map((s) => s.symbol))
export function search(q: string, limit = 10): Schema<'SecuritySearchResponse'> {
  const Q = q.trim().toUpperCase(), seen = new Set<string>()
  const rank = (sym: string, name: string) => sym === Q ? 0 : sym.startsWith(Q) ? 1 : name.toUpperCase().split(/\s+/).some((w) => w.startsWith(Q)) ? 2 : (sym + ' ' + name.toUpperCase()).includes(Q) ? 3 : 9
  const results = DIRECTORY.filter(([s]) => !seen.has(s) && seen.add(s)).map(([symbol, name, type, exchange]) => ({ symbol, name, type, exchange, seeded: SEEDED.has(symbol), r: rank(symbol, name) }))
    .filter((x) => Q && x.r < 9).sort((a, b) => a.r - b.r || Number(b.seeded) - Number(a.seeded) || a.symbol.localeCompare(b.symbol)).slice(0, limit)
    .map(({ r: _r, ...x }) => x)
  return { query: q, results }
}
