import { useState } from 'react'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { BarList } from '@/components/charts/BarList'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt, signClass } from '@/components/charts/format'
import { DataNotices } from '@/components/DataNotices'
import { StatGrid } from '@/components/StatGrid'
import { Badge } from '@/components/ui/badge'
import { Slider } from '@/components/ui/slider'
import { useAccountId } from '@/features/accounts/useAccountId'
import { useDebounced } from '@/lib/debounce'

type Shocks = Required<Schema<'FactorShocks'>>
// Rates and inflation move in percentage points (+1.0 pt = 4 % → 5 %); market and oil move in percent.
const SHOCKS: { key: keyof Shocks; label: string; min: number; max: number; points?: boolean }[] = [
  { key: 'market', label: 'Stock market', min: -0.6, max: 0.4 },
  { key: 'rates', label: '10-year rate', min: -0.03, max: 0.04, points: true },
  { key: 'oil', label: 'Oil price', min: -0.7, max: 1 },
  { key: 'inflation', label: 'Inflation', min: -0.03, max: 0.08, points: true },
]
const DEFAULT_SHOCKS: Shocks = { market: -0.2, rates: 0.01, oil: 0.3, inflation: 0.02 }
const showShock = (v: number, points?: boolean) => points ? `${v > 0 ? '+' : v < 0 ? '−' : ''}${Math.abs(v * 100).toFixed(1)} pts` : fmt.signedPct(v)
// Slider values for each scenario the API lists. The factor shocks are the API's own; the two historical ones are rough factor moves seen in those episodes.
const PRESETS: Record<string, Shocks> = {
  COVID_2020: { market: -0.34, rates: -0.015, oil: -0.6, inflation: -0.01 },
  BEAR_2022: { market: -0.25, rates: 0.025, oil: 0.4, inflation: 0.045 },
  MARKET_DOWN_20: { market: -0.2, rates: 0, oil: 0, inflation: 0 },
  RATES_UP_200BP: { market: -0.05, rates: 0.02, oil: 0, inflation: 0 },
  OIL_SPIKE: { market: -0.05, rates: 0, oil: 0.6, inflation: 0.01 },
}
const METHOD = { OWN_HISTORY: 'From its own past moves', BETA_PROXY: 'From how it follows the market', FACTOR_MODEL: 'From the factor model' } as const

export default function StressPage() {
  const accountId = useAccountId()
  const scenarios = $api.useQuery('get', '/api/v1/stress/scenarios')
  const [shocks, setShocks] = useState<Shocks>(DEFAULT_SHOCKS)
  const live = useDebounced(shocks, 200)
  const r = $api.useQuery('post', '/api/v1/accounts/{accountId}/stress', { params: { path: { accountId } }, body: { shocks: live } }, { placeholderData: (prev) => prev }).data
  const presets = (scenarios.data ?? []).filter((s) => PRESETS[s.id])

  return (
    <div className="space-y-6">
      <ChartCard info="stress" title="Shocks" description="Move a slider and the result updates at once.">
        <div className="grid gap-6 sm:grid-cols-2">
          {SHOCKS.map((f) => (
            <div key={f.key} className="space-y-2">
              <div className="flex justify-between text-sm"><span>{f.label}</span><span className={`tabular-nums ${signClass(shocks[f.key])}`}>{showShock(shocks[f.key], f.points)}</span></div>
              <Slider aria-label={f.label} min={f.min} max={f.max} step={0.005} value={[shocks[f.key]]} onValueChange={([v]) => setShocks((s) => ({ ...s, [f.key]: v }))} />
            </div>
          ))}
        </div>
        <div className="mt-5 flex flex-wrap items-center gap-2 text-sm">
          <span className="text-muted-foreground">Try a scenario:</span>
          {presets.map((s) => (
            <button key={s.id} onClick={() => setShocks(PRESETS[s.id])} title={s.description} className="rounded-sm border px-2.5 py-1 text-xs text-muted-foreground hover:border-primary hover:text-foreground">{s.name}</button>
          ))}
          <button onClick={() => setShocks(DEFAULT_SHOCKS)} className="ml-auto text-xs text-primary hover:underline">Reset sliders</button>
        </div>
      </ChartCard>

      {r && (
        <>
          <DataNotices notices={r.dataNotices} />
          <StatGrid className="sm:grid-cols-2" items={[
            { label: 'Portfolio impact', value: fmt.signedPct(r.portfolioReturn), className: signClass(r.portfolioReturn) },
            { label: 'Profit and loss', value: fmt.signedUsd(r.portfolioPnl), className: signClass(r.portfolioPnl) },
          ]} />
          <ChartCard info="stress" title="Impact by holding" description="Worst first">
            <BarList signed sort={false} max={30} data={[...r.holdings].sort((a, b) => a.estimatedReturn - b.estimatedReturn).map((h) => ({ label: h.symbol, value: h.estimatedReturn, hint: `${METHOD[h.method]} · weight ${fmt.pct(h.weight)}` }))} format={(v) => fmt.signedPct(v)} />
            <div className="mt-3 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">How each holding was estimated:{Object.entries(METHOD).map(([k, v]) => { const n = r.holdings.filter((h) => h.method === k).length; return n ? <Badge key={k} variant="outline">{v} · {n}</Badge> : null })}</div>
          </ChartCard>
        </>
      )}
    </div>
  )
}
