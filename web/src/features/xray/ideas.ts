import type { Schema } from '@/api/types'

type Pos = Schema<'PositionInput'>
export type Idea = { id: string; title: string; why: string; positions: Pos[] }

/** Rule-based rebalance ideas from an analysis. Each idea is a full new position list, measured by the same analyze endpoint. */
export function ideas(positions: Pos[], a: Schema<'PortfolioAnalysisResponse'>): Idea[] {
  const out: Idea[] = []
  const value = (s: string) => positions.find((p) => p.symbol === s)?.value ?? 0
  const isPos = (s: string) => positions.some((p) => p.symbol === s)

  // 1. Two funds that share a lot: fold the smaller one into the larger one.
  const funds = new Set(a.exposures.flatMap((e) => e.sources.map((s) => s.etf)))
  const pair = a.overlaps.find((o) => o.overlap >= 0.2 && funds.has(o.etfA) && funds.has(o.etfB) && isPos(o.etfA) && isPos(o.etfB))
  if (pair) {
    const [keep, drop] = value(pair.etfA) >= value(pair.etfB) ? [pair.etfA, pair.etfB] : [pair.etfB, pair.etfA]
    out.push({ id: 'consolidate', title: `Consolidate ${drop} into ${keep}`, why: `They share ${Math.round(pair.overlap * 100)} % of holdings (${pair.sharedHoldings.slice(0, 4).join(', ')}…).`,
      positions: positions.filter((p) => p.symbol !== drop).map((p) => (p.symbol === keep ? { ...p, value: p.value + value(drop) } : p)) })
  }

  // 2. A stock you hold directly that your funds already own a lot of: halve the direct position, put it in your broadest fund.
  const broad = positions.filter((p) => funds.has(p.symbol)).sort((x, y) => y.value - x.value)[0]?.symbol
  const repeat = a.exposures.find((e) => e.directWeight > 0 && e.viaEtfWeight > 0.005)
  if (repeat && broad) {
    const cut = value(repeat.symbol) / 2
    out.push({ id: 'trim', title: `Trim the repeated ${repeat.symbol} bet`, why: `${repeat.symbol} is ${Math.round(repeat.effectiveWeight * 1000) / 10} % of what you own, ${Math.round(repeat.viaEtfWeight * 1000) / 10} % of it through funds.`,
      positions: positions.map((p) => (p.symbol === repeat.symbol ? { ...p, value: p.value - cut } : p.symbol === broad ? { ...p, value: p.value + cut } : p)) })
  }

  // 3. The position that adds the most risk for its size: cut it to its weight's fair share of risk.
  const top = a.riskContributors[0]
  if (top && top.riskShare > top.weight * 1.5 && broad && top.symbol !== broad) {
    const target = value(top.symbol) * (top.weight / top.riskShare)
    out.push({ id: 'risk', title: `Reduce ${top.symbol}, the top risk source`, why: `It is ${Math.round(top.weight * 100)} % of the money but ${Math.round(top.riskShare * 100)} % of the volatility.`,
      positions: positions.map((p) => (p.symbol === top.symbol ? { ...p, value: target } : p.symbol === broad ? { ...p, value: p.value + value(top.symbol) - target } : p)) })
  }
  return out
}

export const metrics = (a?: Schema<'PortfolioAnalysisResponse'>) => a && ({
  volatility: a.volatility ?? null,
  top10: a.exposures.slice(0, 10).reduce((t, e) => t + e.effectiveWeight, 0),
  maxOverlap: a.overlaps[0]?.overlap ?? 0,
  annualCost: a.costs.annualCost,
})
