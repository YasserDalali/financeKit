import type { Schema } from '@/api/types'
import { freshness } from './fixtures'
import { rnd } from './series-ext'

const UNITS: Record<string, [string, Schema<'Frequency'>, number, number]> = {
  CPI: ['Index 1982-84=100', 'MONTHLY', 180, 0.0022], UNEMPLOYMENT: ['%', 'MONTHLY', 5.5, 0], REAL_GDP: ['Billions of chained 2017 USD', 'QUARTERLY', 14000, 0.005],
  FED_FUNDS: ['%', 'MONTHLY', 2, 0], T10Y: ['%', 'MONTHLY', 3.2, 0], WTI: ['USD per barrel', 'MONTHLY', 70, 0], BRENT: ['USD per barrel', 'MONTHLY', 74, 0],
  NATGAS: ['USD per MMBtu', 'MONTHLY', 3.5, 0], GOLD: ['USD per troy ounce', 'MONTHLY', 1200, 0.006], COPPER: ['USD per metric ton', 'MONTHLY', 6500, 0.002],
}

export function series(id: string): Schema<'MacroSeriesResponse'> {
  const [unit, frequency, start, drift] = UNITS[id] ?? UNITS.CPI, r = rnd(`m${id}`), step = frequency === 'QUARTERLY' ? 3 : 1
  let v = start
  const points = Array.from({ length: Math.floor(300 / step) }, (_, i) => {
    const d = new Date(2001, i * step, 1)
    v = drift ? v * (1 + drift + (r() - 0.5) * drift) : Math.max(0.1, v + (r() - 0.5) * (start * 0.06))
    return { date: d.toISOString().slice(0, 10), value: +v.toFixed(2) }
  })
  return { id: id as Schema<'MacroSeriesId'>, unit, frequency, points, freshness: freshness(id === 'WTI' || id === 'BRENT' || id === 'NATGAS' ? 'eia' : 'bls') }
}

export const recessions = (): Schema<'RecessionsResponse'> => ({
  recessions: [{ start: '2001-03-01', end: '2001-11-01' }, { start: '2007-12-01', end: '2009-06-01' }, { start: '2020-02-01', end: '2020-04-01' }],
  freshness: freshness('nber'),
})

export function country(indicator: string, iso3: string): Schema<'CountrySeriesResponse'> {
  const r = rnd(`c${indicator}${iso3}`), base = indicator === 'UNEMPLOYMENT' ? 6 : indicator === 'INFLATION' ? 2.5 : 2
  return { indicator: indicator as Schema<'GlobalIndicator'>, iso3: iso3.toUpperCase(),
    points: Array.from({ length: 25 }, (_, i) => ({ date: `${2000 + i}-01-01`, value: +(base + (r() - 0.5) * 4).toFixed(2) })), freshness: freshness('worldbank') }
}

export function factors(): Schema<'FactorsResponse'> {
  const r = rnd('ff'), list: Schema<'FactorReturnDto'>[] = []
  for (let i = 0; i < 240; i++) {
    const d = new Date(2006, i, 1).toISOString().slice(0, 7)
    list.push({ month: d, factor: 'MKT_RF', value: (r() - 0.45) * 0.08 }, { month: d, factor: 'SMB', value: (r() - 0.5) * 0.04 }, { month: d, factor: 'HML', value: (r() - 0.5) * 0.045 })
  }
  return { factors: list, freshness: freshness('french') }
}

export const trade = (reporter: string, partner: string, year: number): Schema<'TradeFlowsResponse'> => {
  const r = rnd(`t${reporter}${partner}`)
  return { flows: Array.from({ length: 10 }, (_, i) => [
    { year: year - 9 + i, reporter, partner, flow: 'IMPORT' as const, valueUsd: (380 + r() * 120) * 1e9, hsCode: null },
    { year: year - 9 + i, reporter, partner, flow: 'EXPORT' as const, valueUsd: (120 + r() * 50) * 1e9, hsCode: null },
  ]).flat(), freshness: freshness('comtrade') }
}
