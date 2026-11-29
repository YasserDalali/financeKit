import type { Schema } from '@/api/types'
import { accounts, freshness } from './fixtures'
import { corr, cov, lastClose, positions, prices, returns, rnd, sec } from './universe'

type Notices = Schema<'DataNotice'>[]
const notices = (): Notices => [{ symbol: 'VNQ', resource: 'prices', source: 'tiingo', fetchedAt: new Date(Date.now() - 3 * 864e5).toISOString(), stale: true, missing: false }]
const cashOf = (id: number) => accounts.find((a) => a.id === id)?.cashBalance ?? 10000

export function portfolio(id: number): Schema<'PortfolioResponse'> {
  const holdings = positions(id).map(([symbol, quantity]) => {
    const s = sec(symbol), p = lastClose(symbol)
    return { symbol, name: s.name, assetType: s.type, quantity, currentPrice: p, currentValue: +(p * quantity).toFixed(2), currency: 'USD' as const }
  })
  const total = holdings.reduce((t, h) => t + h.currentValue, 0)
  return { accountId: id, currency: 'USD', cashBalance: cashOf(id), holdings, totalHoldingsValue: total, totalAccountValue: total + cashOf(id), dataNotices: notices() }
}

export function profitLoss(id: number): Schema<'ProfitLossResponse'> {
  const holdings = positions(id).map(([symbol, quantity, cost]) => {
    const value = lastClose(symbol) * quantity, invested = cost * quantity
    return { symbol, quantity, netInvested: invested, currentValue: value, profitLoss: value - invested, profitLossPercent: (value - invested) / invested, currency: 'USD' as const }
  })
  return { accountId: id, currency: 'USD', holdings, totalProfitLoss: holdings.reduce((t, h) => t + h.profitLoss, 0), dataNotices: [] }
}

export function valueHistory(id: number): Schema<'ValueHistoryResponse'> {
  const pos = positions(id), days = prices('SPY').slice(-260)
  let invested = pos.reduce((t, [, q, c]) => t + q * c, 0) * 0.85
  const points = days.map((d, k) => {
    if (k % 60 === 59) invested += 2500
    const holdingsValue = pos.reduce((t, [s, q]) => t + q * (prices(s).find((x) => x.date === d.date)?.close ?? lastClose(s)), 0)
    const cash = cashOf(id)
    return { date: d.date, totalValue: holdingsValue + cash, holdingsValue, cash, netInvested: invested + cash }
  })
  return { accountId: id, currency: 'USD', points, dataNotices: [] }
}

const portfolioReturns = (id: number) => {
  const pos = positions(id), w = pos.map(([s, q]) => q * lastClose(s)), tot = w.reduce((a, b) => a + b, 0)
  const rs = pos.map(([s]) => returns(prices(s).slice(-261).map((p) => p.close)))
  return rs[0].map((_, t) => rs.reduce((acc, r, i) => acc + (w[i] / tot) * r[t], 0))
}

export function risk(id: number): Schema<'RiskScoreResponse'> {
  const p = portfolio(id), r = rnd(`risk${id}`)
  const levels: Schema<'RiskLevel'>[] = ['LOW', 'MEDIUM', 'HIGH', 'VERY_HIGH']
  const breakdown = p.holdings.map((h) => {
    const vol = Math.sqrt(cov(returns(prices(h.symbol).slice(-91).map((x) => x.close)), returns(prices(h.symbol).slice(-91).map((x) => x.close))) * 252)
    return { symbol: h.symbol, riskLevel: levels[Math.min(3, Math.floor(vol / 0.12))], weight: h.currentValue / p.totalHoldingsValue, volatility: vol, sampleSize: 90 }
  })
  return { accountId: id, score: Math.round(40 + r() * 35), level: 'MEDIUM', strategy: 'VOLATILITY', breakdown, dataNotices: notices() }
}

export function beta(id: number): Schema<'BetaResponse'> {
  const spy = returns(prices('SPY').slice(-91).map((p) => p.close)), p = portfolio(id)
  const holdings = p.holdings.map((h) => {
    const r = returns(prices(h.symbol).slice(-91).map((x) => x.close))
    return { symbol: h.symbol, beta: +(cov(r, spy) / cov(spy, spy)).toFixed(2), weight: h.currentValue / p.totalHoldingsValue }
  })
  return { accountId: id, portfolioBeta: +holdings.reduce((t, h) => t + h.beta * h.weight, 0).toFixed(2), benchmark: 'SPY', holdings, dataNotices: [] }
}

export function alpha(id: number): Schema<'AlphaResponse'> {
  const b = beta(id).portfolioBeta, pr = portfolioReturns(id), spy = returns(prices('SPY').slice(-261).map((p) => p.close))
  const rp = Math.exp(pr.reduce((a, x) => a + x, 0)) - 1, rm = Math.exp(spy.reduce((a, x) => a + x, 0)) - 1, rf = 0.045
  return { accountId: id, alpha: rp - (rf + b * (rm - rf)), portfolioReturn: rp, benchmarkReturn: rm, beta: b, riskFree: rf, benchmark: 'SPY', dataNotices: [] }
}

export function correlation(id: number): Schema<'CorrelationResponse'> {
  const symbols = positions(id).map(([s]) => s)
  const rs = symbols.map((s) => returns(prices(s).slice(-91).map((p) => p.close)))
  const matrix = rs.map((a) => rs.map((b) => +corr(a, b).toFixed(2)))
  const pairs = matrix.flatMap((row, i) => row.filter((_, j) => j > i))
  return { accountId: id, symbols, matrix, averagePairwiseCorrelation: pairs.reduce((a, b) => a + b, 0) / pairs.length, dataNotices: [] }
}

const underwater = (values: number[]) => { let peak = -Infinity; return values.map((v) => ((peak = Math.max(peak, v)), v / peak - 1)) }

export function drawdown(id: number): Schema<'DrawdownResponse'> {
  const vh = valueHistory(id).points, dd = underwater(vh.map((p) => p.holdingsValue))
  const holdings = positions(id).map(([s]) => ({ symbol: s, maxDrawdown: Math.min(...underwater(prices(s).slice(-260).map((p) => p.close))) }))
  return { accountId: id, maxDrawdown: Math.min(...dd), currentDrawdown: dd.at(-1)!, holdings, series: vh.map((p, i) => ({ date: p.date, drawdown: dd[i] })), dataNotices: [] }
}

export function downside(id: number): Schema<'DownsideResponse'> {
  const r = portfolioReturns(id), neg = r.filter((x) => x < 0)
  const dd = Math.sqrt(neg.reduce((a, x) => a + x * x, 0) / r.length) * Math.sqrt(252)
  const ann = (Math.exp(r.reduce((a, x) => a + x, 0)) - 1)
  return { accountId: id, downsideDeviation: dd, sortinoRatio: (ann - 0.045) / dd, downsideBeta: +(beta(id).portfolioBeta * 1.08).toFixed(2), worstDay: Math.min(...r), benchmark: 'SPY', dataNotices: [] }
}

export function sectorExposure(id: number): Schema<'SectorExposureResponse'> {
  const p = portfolio(id), by = new Map<string, { value: number; symbols: string[] }>()
  for (const h of p.holdings) {
    const s = sec(h.symbol).sector === 'UNKNOWN' ? 'DIVERSIFIED_FUNDS' : sec(h.symbol).sector
    const e = by.get(s) ?? { value: 0, symbols: [] }; e.value += h.currentValue; e.symbols.push(h.symbol); by.set(s, e)
  }
  return { accountId: id, sectors: [...by].map(([sector, e]) => ({ sector, value: e.value, weight: e.value / p.totalHoldingsValue, symbols: e.symbols })), dataNotices: [] }
}

export function diversification(id: number): Schema<'DiversificationResponse'> {
  const p = portfolio(id), w = p.holdings.map((h) => h.currentValue / p.totalHoldingsValue), hhi = w.reduce((a, x) => a + x * x, 0)
  const types = new Map<string, number>(); p.holdings.forEach((h) => types.set(h.assetType, (types.get(h.assetType) ?? 0) + h.currentValue))
  return { accountId: id, score: Math.round((1 - hhi) * 100), hhiIndex: hhi, holdingCount: p.holdings.length, sectorCount: sectorExposure(id).sectors.length, assetTypeCount: types.size,
    assetTypeBreakdown: [...types].map(([assetType, value]) => ({ assetType, value, weight: value / p.totalHoldingsValue })), dataNotices: [] } as Schema<'DiversificationResponse'>
}

const ETF_TOP: Record<string, [string, number][]> = {
  SPY: [['AAPL', 0.07], ['MSFT', 0.068], ['NVDA', 0.065], ['AMZN', 0.038], ['META', 0.025], ['GOOGL', 0.022], ['JPM', 0.013], ['XOM', 0.011]],
  QQQ: [['MSFT', 0.088], ['AAPL', 0.087], ['NVDA', 0.083], ['AMZN', 0.054], ['META', 0.05], ['AVGO', 0.048], ['GOOGL', 0.026]],
  VNQ: [['PLD', 0.07], ['AMT', 0.065], ['EQIX', 0.06], ['WELL', 0.05]],
  SCHD: [['KO', 0.042], ['PEP', 0.041], ['ABBV', 0.04], ['CVX', 0.039], ['HD', 0.038]],
}
export const etfTop = (etf: string) => ETF_TOP[etf.toUpperCase()] ?? []

export function lookThrough(id: number): Schema<'LookThroughResponse'> {
  const p = portfolio(id), tot = p.totalHoldingsValue, map = new Map<string, Schema<'LookThroughExposure'>>()
  const add = (symbol: string, direct: number, via: number, etf?: string) => {
    const e = map.get(symbol) ?? { symbol, name: sec(symbol).name, effectiveWeight: 0, directWeight: 0, viaEtfWeight: 0, sources: [] }
    e.directWeight += direct; e.viaEtfWeight += via; e.effectiveWeight += direct + via
    if (etf) e.sources.push({ etf, weight: via }); map.set(symbol, e)
  }
  for (const h of p.holdings) {
    const w = h.currentValue / tot
    if (h.assetType === 'ETF' && etfTop(h.symbol).length) etfTop(h.symbol).forEach(([s, x]) => add(s, 0, w * x, h.symbol))
    else add(h.symbol, w, 0)
  }
  return { accountId: id, totalValue: tot, exposures: [...map.values()].sort((a, b) => b.effectiveWeight - a.effectiveWeight), unresolvedEtfs: p.holdings.filter((h) => h.assetType === 'ETF' && !etfTop(h.symbol).length).map((h) => h.symbol), dataNotices: [] }
}

export function overlap(id: number): Schema<'OverlapResponse'> {
  const etfs = positions(id).map(([s]) => s).filter((s) => etfTop(s).length)
  const pairs = etfs.flatMap((a, i) => etfs.slice(i + 1).map((b) => {
    const A = new Map(etfTop(a)), shared = etfTop(b).filter(([s]) => A.has(s))
    return { etfA: a, etfB: b, overlap: shared.reduce((t, [s, w]) => t + Math.min(w, A.get(s)!), 0), sharedHoldings: shared.map(([s]) => s) }
  }))
  return { accountId: id, pairs, unresolvedEtfs: [], dataNotices: [] }
}

export function transactions(id: number, page: number, size: number): Schema<'PageOfTransactions'> {
  const r = rnd(`tx${id}`), all = positions(id).flatMap(([s, q, c], i) => [0, 1, 2].map((k) => ({
    id: i * 3 + k + 1, accountId: id, symbol: s, transactionType: (k === 2 && r() > 0.5 ? 'SELL' : 'BUY') as Schema<'TransactionType'>,
    quantity: Math.max(1, Math.round(q / 3)), unitPrice: +(c * (0.9 + r() * 0.2)).toFixed(2), totalAmount: 0, currency: 'USD' as const,
    transactionDate: new Date(Date.now() - (i * 3 + k + 1) * 9 * 864e5).toISOString(),
  }))).map((t) => ({ ...t, totalAmount: +(t.quantity * t.unitPrice).toFixed(2) }))
  const content = all.slice(page * size, page * size + size)
  return { content, page, size, totalElements: all.length, totalPages: Math.ceil(all.length / size), first: page === 0, last: (page + 1) * size >= all.length }
}

export const SCENARIOS: Schema<'ScenarioResponse'>[] = [
  { id: 'COVID_2020', name: 'COVID crash', kind: 'HISTORICAL', start: '2020-02-19', end: '2020-03-23', description: 'S&P 500 peak to trough, February to March 2020.' },
  { id: 'BEAR_2022', name: '2022 rate-hike bear market', kind: 'HISTORICAL', start: '2022-01-03', end: '2022-10-12', description: 'Stocks and bonds fell together as rates rose.' },
  { id: 'Q4_2018', name: 'Q4 2018 sell-off', kind: 'HISTORICAL', start: '2018-09-20', end: '2018-12-24', description: 'Fed tightening and trade-war fears.' },
  { id: 'MARKET_DOWN_20', name: 'Market falls 20 %', kind: 'FACTOR_SHOCK', start: null, end: null, description: "Broad market down 20 %, scaled by each holding's beta." },
  { id: 'RATES_UP_200BP', name: 'Rates up 2 points', kind: 'FACTOR_SHOCK', start: null, end: null, description: 'Ten-year yield up 2 percentage points.' },
  { id: 'OIL_SPIKE', name: 'Oil up 60 %', kind: 'FACTOR_SHOCK', start: null, end: null, description: 'Oil price up 60 % with a mild market drop.' },
]

export function stress(id: number, scenarioId: string | null, shocks?: Schema<'FactorShocks'> | null): Schema<'StressResultResponse'> {
  const p = portfolio(id), b = beta(id), depth: Record<string, number> = { COVID_2020: -0.34, BEAR_2022: -0.25, Q4_2018: -0.2 }
  const mkt = scenarioId && depth[scenarioId] !== undefined ? depth[scenarioId] : (shocks?.market ?? -0.1) - (shocks?.rates ?? 0) * 2 + (shocks?.oil ?? 0) * 0.05
  const holdings = p.holdings.map((h) => {
    const bb = b.holdings.find((x) => x.symbol === h.symbol)?.beta ?? 1, own = h.symbol === 'SPY' || h.symbol === 'XOM'
    return { symbol: h.symbol, weight: h.currentValue / p.totalHoldingsValue, estimatedReturn: +(mkt * bb * (sec(h.symbol).sector === 'ENERGY' && shocks?.oil ? 0.6 : 1)).toFixed(4),
      method: (scenarioId === 'custom' || !scenarioId ? 'FACTOR_MODEL' : own ? 'OWN_HISTORY' : 'BETA_PROXY') as Schema<'StressMethod'> }
  })
  const ret = holdings.reduce((t, h) => t + h.weight * h.estimatedReturn, 0)
  return { accountId: id, scenarioId, portfolioReturn: ret, portfolioPnl: ret * p.totalHoldingsValue, holdings, dataNotices: [] }
}

export function signals(id: number): Schema<'SignalsResponse'> {
  return { accountId: id, holdings: positions(id).map(([s]) => {
    const r = rnd(`sig${s}`), stock = sec(s).type === 'STOCK'
    return { symbol: s, insiderNetShares90d: stock ? Math.round((r() - 0.6) * 40000) : null,
      latestRating: stock ? { month: new Date().toISOString().slice(0, 7), strongBuy: Math.round(r() * 12), buy: Math.round(r() * 18), hold: Math.round(r() * 10), sell: Math.round(r() * 3), strongSell: Math.round(r() * 1) } : null,
      nextEarnings: stock && r() > 0.3 ? { date: new Date(Date.now() + Math.round(r() * 28 + 2) * 864e5).toISOString().slice(0, 10), timing: r() > 0.5 ? 'amc' : 'bmo' } : null }
  }), dataNotices: [] } as Schema<'SignalsResponse'>
}

export { freshness }

const FACTORS = ['MKT_RF', 'SMB', 'HML'] as const
export function factorExposure(id: number): Schema<'FactorExposureResponse'> {
  const p = portfolio(id)
  const holdings = p.holdings.map((h) => {
    const r = rnd(`ff${h.symbol}`), growth = sec(h.symbol).sector === 'INFORMATION_TECHNOLOGY'
    return { symbol: h.symbol, weight: h.currentValue / p.totalHoldingsValue, loadings: [
      { factor: 'MKT_RF' as const, beta: +(0.7 + r() * 0.6).toFixed(2), tStat: +(6 + r() * 10).toFixed(1) },
      { factor: 'SMB' as const, beta: +((r() - 0.6) * 0.5).toFixed(2), tStat: +((r() - 0.5) * 4).toFixed(1) },
      { factor: 'HML' as const, beta: +((growth ? -0.4 : 0.2) + (r() - 0.5) * 0.4).toFixed(2), tStat: +((r() - 0.5) * 5).toFixed(1) },
    ] }
  })
  const factors = FACTORS.map((f) => ({ factor: f, beta: +holdings.reduce((t, h) => t + h.weight * h.loadings.find((l) => l.factor === f)!.beta, 0).toFixed(2), tStat: f === 'MKT_RF' ? 14.2 : f === 'SMB' ? -1.6 : -2.4 }))
  return { accountId: id, model: 'FF3', months: 60, rSquared: 0.91, alpha: 0.0012, factors, holdings, dataNotices: [] }
}

const COUNTRY: Record<string, [string, string, string]> = { USA: ['United States', 'North America', ''], IRL: ['Ireland', 'Europe', ''], GBR: ['United Kingdom', 'Europe', ''], NLD: ['Netherlands', 'Europe', ''], CHE: ['Switzerland', 'Europe', ''], TWN: ['Taiwan', 'Asia Pacific', ''], CAN: ['Canada', 'North America', ''] }
export function geography(id: number): Schema<'GeographyExposureResponse'> {
  const p = portfolio(id), tot = p.totalHoldingsValue
  const split: [string, number][] = [['USA', 0.86], ['IRL', 0.04], ['GBR', 0.025], ['NLD', 0.02], ['CHE', 0.015], ['TWN', 0.012], ['CAN', 0.01]]
  const countries = split.map(([iso3, w]) => ({ iso3, country: COUNTRY[iso3][0], region: COUNTRY[iso3][1], weight: w * 0.982, value: w * 0.982 * tot }))
  const regions = [...new Set(countries.map((c) => c.region))].map((region) => ({ region, weight: countries.filter((c) => c.region === region).reduce((t, c) => t + c.weight, 0) }))
  return { accountId: id, countries: [...countries, { iso3: null, country: null, region: null, weight: 0.018, value: 0.018 * tot }], regions, unresolvedWeight: 0.018, dataNotices: [] }
}

export function monteCarlo(id: number, horizonDays = 252, paths = 5000): Schema<'MonteCarloResponse'> {
  const start = portfolio(id).totalHoldingsValue, mu = 0.08 / 252, sigma = 0.17 / Math.sqrt(252), steps = 60
  const z = { p5: -1.645, p25: -0.674, p50: 0, p75: 0.674, p95: 1.645 }
  const bands = Array.from({ length: steps + 1 }, (_, i) => {
    const t = Math.round((horizonDays * i) / steps), v = (k: keyof typeof z) => start * Math.exp((mu - sigma ** 2 / 2) * t + z[k] * sigma * Math.sqrt(t))
    return { day: t, p5: v('p5'), p25: v('p25'), p50: v('p50'), p75: v('p75'), p95: v('p95') }
  })
  const end = bands.at(-1)!, sT = sigma * Math.sqrt(horizonDays), m = (mu - sigma ** 2 / 2) * horizonDays
  const pLoss = 0.5 * (1 + erf((0 - m) / (sT * Math.SQRT2)))
  return { accountId: id, horizonDays, paths, startValue: start, bands, var95: end.p5 / start - 1, cvar95: (end.p5 / start - 1) * 1.25, probabilityOfLoss: pLoss, expectedValue: start * Math.exp(mu * horizonDays), dataNotices: [] }
}
function erf(x: number) { // Abramowitz-Stegun
  const t = 1 / (1 + 0.3275911 * Math.abs(x)), y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x)
  return x >= 0 ? y : -y
}
