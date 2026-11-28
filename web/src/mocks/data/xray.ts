import type { Schema } from '@/api/types'
import { etfTop } from './accounts'
import { freshness } from './fixtures'
import { SP_SECTORS } from './research'
import { cov, lastClose, positions as accountPositions, prices, returns, sec } from './universe'

export const EXPENSE: Record<string, number> = { SPY: 0.000945, VOO: 0.0003, VTI: 0.0003, IVV: 0.0003, QQQ: 0.002, VNQ: 0.0013, SCHD: 0.0006, GLD: 0.004, AGG: 0.0003, VT: 0.0006, XLK: 0.0009 }
export const YIELD: Record<string, number> = { SPY: 0.012, VOO: 0.0125, VTI: 0.013, QQQ: 0.006, VNQ: 0.039, SCHD: 0.036, GLD: 0, AGG: 0.037, KO: 0.03, JNJ: 0.031, XOM: 0.034, JPM: 0.022, AAPL: 0.005, MSFT: 0.007, NVDA: 0.0003 }
const SECTOR_OF = new Map(SP_SECTORS.flatMap(([s, list]) => list.map((x) => [x, s] as const)))
const sectorOf = (s: string) => SECTOR_OF.get(s) ?? (sec(s).sector === 'UNKNOWN' ? 'DIVERSIFIED' : sec(s).sector)
const isFund = (s: string) => sec(s).type === 'ETF' || s in EXPENSE

export function costs(pos: Schema<'PositionInput'>[], taxRate = 0.15): Schema<'CostSummary'> {
  const total = pos.reduce((t, p) => t + p.value, 0)
  const rows = pos.map((p) => {
    // No expense-ratio source in the data waterfall yet: always null (docs/data-sources/contracts.md).
    const y = YIELD[p.symbol] ?? null
    return { symbol: p.symbol, value: p.value, expenseRatio: null, annualCost: null, dividendYield: y, annualIncome: y === null ? null : y * p.value }
  })
  const income = rows.reduce((t, r) => t + (r.annualIncome ?? 0), 0)
  return { weightedExpenseRatio: null, annualCost: null, portfolioYield: income / total, annualIncome: income, taxRate, taxDrag: (income / total) * taxRate, positions: rows }
}

function riskStats(pos: Schema<'PositionInput'>[]) {
  const total = pos.reduce((t, p) => t + p.value, 0), w = pos.map((p) => p.value / total)
  const rs = pos.map((p) => returns(prices(p.symbol).slice(-253).map((x) => x.close)))
  const C = rs.map((a) => rs.map((b) => cov(a, b) * 252))
  const Cw = C.map((row) => row.reduce((t, c, j) => t + c * w[j], 0))
  const variance = w.reduce((t, wi, i) => t + wi * Cw[i], 0), vol = Math.sqrt(variance)
  const port = rs[0].map((_, t) => rs.reduce((a, r, i) => a + w[i] * r[t], 0))
  const spy = returns(prices('SPY').slice(-253).map((x) => x.close))
  let peak = 1, v = 1, mdd = 0
  for (const r of port) { v *= Math.exp(r); peak = Math.max(peak, v); mdd = Math.min(mdd, v / peak - 1) }
  return {
    volatility: vol, beta: cov(port, spy) / cov(spy, spy), maxDrawdown: mdd,
    contributors: pos.map((p, i) => ({ symbol: p.symbol, weight: w[i], riskShare: (w[i] * Cw[i]) / variance, marginal: Cw[i] / vol })),
  }
}

export function analyze(req: Schema<'PortfolioAnalysisRequest'>): Schema<'PortfolioAnalysisResponse'> {
  const pos = req.positions.map((p) => ({ symbol: p.symbol.toUpperCase(), value: p.value }))
  const total = pos.reduce((t, p) => t + p.value, 0)
  const map = new Map<string, Schema<'LookThroughExposure'>>()
  let known = 0
  const add = (symbol: string, direct: number, via: number, etf?: string) => {
    const e = map.get(symbol) ?? { symbol, name: sec(symbol).name, effectiveWeight: 0, directWeight: 0, viaEtfWeight: 0, sources: [] }
    e.directWeight += direct; e.viaEtfWeight += via; e.effectiveWeight += direct + via
    if (etf) e.sources.push({ etf, weight: via }); map.set(symbol, e)
  }
  for (const p of pos) {
    const w = p.value / total
    if (isFund(p.symbol)) {
      const top = etfTop(p.symbol)
      top.forEach(([s, x]) => add(s, 0, w * x, p.symbol))
      known += w * top.reduce((t, [, x]) => t + x, 0)
    } else { add(p.symbol, w, 0); known += w }
  }
  const funds = pos.filter((p) => isFund(p.symbol) && etfTop(p.symbol).length)
  const overlaps: Schema<'OverlapPair'>[] = []
  funds.forEach((a, i) => funds.slice(i + 1).forEach((b) => {
    const A = new Map(etfTop(a.symbol)), shared = etfTop(b.symbol).filter(([s]) => A.has(s))
    overlaps.push({ etfA: a.symbol, etfB: b.symbol, overlap: shared.reduce((t, [s, x]) => t + Math.min(x, A.get(s)!), 0), sharedHoldings: shared.map(([s]) => s) })
  }))
  for (const s of pos.filter((p) => !isFund(p.symbol))) for (const f of funds) {
    const x = new Map(etfTop(f.symbol)).get(s.symbol)
    if (x) overlaps.push({ etfA: s.symbol, etfB: f.symbol, overlap: x, sharedHoldings: [s.symbol] })
  }
  const sectors = new Map<string, number>()
  for (const e of map.values()) sectors.set(sectorOf(e.symbol), (sectors.get(sectorOf(e.symbol)) ?? 0) + e.effectiveWeight)
  const r = riskStats(pos)
  const countries = [['USA', 'United States', 'North America', 0.9], ['IRL', 'Ireland', 'Europe', 0.04], ['NLD', 'Netherlands', 'Europe', 0.02], ['TWN', 'Taiwan', 'Asia Pacific', 0.015]] as const
  return {
    totalValue: total, identifiedCoverage: known,
    exposures: [...map.values()].sort((a, b) => b.effectiveWeight - a.effectiveWeight),
    overlaps: overlaps.sort((a, b) => b.overlap - a.overlap),
    sectors: [...sectors].map(([sector, weight]) => ({ sector, weight: weight / known })).sort((a, b) => b.weight - a.weight),
    countries: [...countries.map(([iso3, country, region, w]) => ({ iso3, country, region, weight: w * known, value: w * known * total })),
      { iso3: null, country: null, region: null, weight: Math.max(0, 1 - known * 0.975), value: Math.max(0, 1 - known * 0.975) * total }],
    riskContributors: r.contributors.sort((a, b) => b.riskShare - a.riskShare),
    volatility: r.volatility, beta: r.beta, maxDrawdown: r.maxDrawdown, benchmark: req.benchmark ?? 'VT',
    costs: costs(pos, req.taxRate ?? 0.15), dataNotices: [],
  }
}

export const accountPositionsInput = (id: number) => accountPositions(id).map(([symbol, q]) => ({ symbol, value: q * lastClose(symbol) }))

export function riskContributions(id: number): Schema<'RiskContributionsResponse'> {
  const r = riskStats(accountPositionsInput(id))
  return { accountId: id, volatility: r.volatility, contributions: r.contributors.sort((a, b) => b.riskShare - a.riskShare), dataNotices: [] }
}

export function accountCosts(id: number, taxRate: number): Schema<'CostsResponse'> {
  const pos = accountPositionsInput(id)
  return { accountId: id, totalValue: pos.reduce((t, p) => t + p.value, 0), costs: costs(pos, taxRate), dataNotices: [] }
}

export function fundProfile(symbol: string): Schema<'FundProfileResponse'> {
  const s = symbol.toUpperCase(), styles: Record<string, string> = { SPY: 'Large Blend', VOO: 'Large Blend', VTI: 'Large Blend', QQQ: 'Large Growth', SCHD: 'Large Value', VNQ: 'Mid Value', GLD: 'Commodity' }
  return { symbol: s, name: sec(s).name, expenseRatio: null, dividendYield: YIELD[s] ?? null, style: styles[s] ?? null, holdingsCount: s === 'VTI' ? 3515 : s === 'QQQ' ? 101 : 503, holdingsAsOf: '2026-09-30', freshness: freshness('sec') }
}
