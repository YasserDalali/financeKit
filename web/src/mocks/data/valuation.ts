import type { Schema } from '@/api/types'
import { lastClose, sec } from './universe'

const up = (value: number, price: number) => (price ? value / price - 1 : null)

export function dcf(b: Schema<'DcfRequest'>): Schema<'DcfOutcome'> {
  const price = lastClose(b.ticker), iv = price * (1.05 + (b.growthRate ?? 0.08) - (b.discountRate - 0.09) * 3)
  return { ticker: b.ticker.toUpperCase(), price, result: { intrinsicValue: iv, pvFcf: iv * 0.38, pvTerminal: iv * 0.62, upside: up(iv, price) } }
}
export function ddm(b: Schema<'DdmRequest'>): Schema<'DdmOutcome'> {
  const price = lastClose(b.ticker), d = b.dividendPerShare ?? price * 0.02, iv = (d * (1 + b.terminalGrowthRate)) / Math.max(0.01, b.discountRate - b.terminalGrowthRate)
  return { ticker: b.ticker.toUpperCase(), price, dividendPerShare: d, model: b.highGrowthYears ? 'two-stage' : 'gordon', result: { intrinsicValue: iv, pvDividends: iv * 0.3, pvTerminal: iv * 0.7, upside: up(iv, price) } }
}
export function lynch(b: Schema<'LynchRequest'>): Schema<'LynchOutcome'> {
  const price = lastClose(b.ticker), eps = b.eps ?? price / 28, g = b.growthRate ?? 0.12, fair = eps * g * 100
  return { ticker: b.ticker.toUpperCase(), price, eps, growthRate: g, result: { fairValue: fair, pe: price / eps, peg: price / eps / (g * 100), lynchRatio: (g * 100 + 0.6) / (price / eps), upside: up(fair, price) } }
}
export function analyze(b: Schema<'AnalyzeRequest'>): Schema<'PeerOutcome'> {
  return { ticker: b.ticker.toUpperCase(), sector: sec(b.ticker).sector, metric: b.metric.toUpperCase() as Schema<'ValuationMetric'>, value: 31.4, quartiles: { q1: 18.2, median: 24.6, q3: 33.1 }, signal: 'FAIRLY_VALUED' }
}
export function compare(b: Schema<'CompareRequest'>): Schema<'CompareOutcome'> {
  const d = dcf(b as Schema<'DcfRequest'>)
  return { peer: analyze(b), price: d.price, dcf: d.result, verdict: 'HOLD' }
}
