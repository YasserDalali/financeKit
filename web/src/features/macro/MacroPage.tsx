import { useState } from 'react'
import { useQueries } from '@tanstack/react-query'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt } from '@/components/charts/format'
import { StackedBars } from '@/components/charts/StackedBars'
import { TimeSeriesChart } from '@/components/charts/TimeSeriesChart'
import { PageHeader } from '@/components/PageHeader'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'

const SERIES: [Schema<'MacroSeriesId'>, string][] = [['CPI', 'Consumer prices'], ['UNEMPLOYMENT', 'Unemployment'], ['REAL_GDP', 'Real GDP'], ['FED_FUNDS', 'Fed funds rate'], ['T10Y', '10-year Treasury'], ['WTI', 'Oil (WTI)'], ['BRENT', 'Oil (Brent)'], ['NATGAS', 'Natural gas'], ['GOLD', 'Gold'], ['COPPER', 'Copper']]
const COUNTRIES = ['USA', 'CHN', 'DEU', 'JPN', 'GBR']
const INDICATORS: [Schema<'GlobalIndicator'>, string][] = [['GDP_GROWTH', 'GDP growth'], ['INFLATION', 'Inflation'], ['UNEMPLOYMENT', 'Unemployment']]

export default function MacroPage() {
  const [id, setId] = useState<Schema<'MacroSeriesId'>>('CPI')
  const [indicator, setIndicator] = useState<Schema<'GlobalIndicator'>>('INFLATION')
  const series = $api.useQuery('get', '/api/v1/macro/series/{seriesId}', { params: { path: { seriesId: id } } })
  const rec = $api.useQuery('get', '/api/v1/macro/recessions')
  const factors = $api.useQuery('get', '/api/v1/macro/factors')
  const trade = $api.useQuery('get', '/api/v1/macro/trade', { params: { query: { reporter: 'USA', partner: 'CHN', year: 2025 } } })
  const countries = useQueries({ queries: COUNTRIES.map((iso3) => $api.queryOptions('get', '/api/v1/macro/countries/{iso3}/{indicator}', { params: { path: { iso3, indicator } } })) })

  // Merge country series on date; values are percent.
  const byYear = new Map<string, Record<string, string | number>>()
  countries.forEach((c, i) => c.data?.points.forEach((p) => byYear.set(p.date, { ...(byYear.get(p.date) ?? { date: p.date }), [COUNTRIES[i]]: p.value })))

  // Cumulative growth of $1 per factor.
  const cum = new Map<string, Record<string, string | number>>(), acc: Record<string, number> = {}
  for (const f of factors.data?.factors ?? []) {
    acc[f.factor] = (acc[f.factor] ?? 1) * (1 + f.value)
    cum.set(f.month, { ...(cum.get(f.month) ?? { date: `${f.month}-01` }), [f.factor]: acc[f.factor] })
  }
  const flows = new Map<number, Record<string, number>>()
  trade.data?.flows.forEach((f) => flows.set(f.year, { ...(flows.get(f.year) ?? { year: f.year }), [f.flow === 'IMPORT' ? 'imports' : 'exports']: f.valueUsd }))

  return (
    <div className="space-y-6">
      <PageHeader title="Macro" description="Rates, inflation, growth, commodities, factor returns and trade on one page. Shaded bands are US recessions. Scroll on a chart to zoom." />
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="lg:col-span-2">
          <ChartCard title={SERIES.find(([k]) => k === id)?.[1] ?? id} description={series.data ? `${series.data.unit} · ${series.data.frequency.toLowerCase()}` : undefined} freshness={series.data?.freshness} loading={series.isPending} error={series.isError}
            action={<Select value={id} onValueChange={(x) => setId(x as Schema<'MacroSeriesId'>)}><SelectTrigger className="w-44"><SelectValue /></SelectTrigger><SelectContent>{SERIES.map(([k, l]) => <SelectItem key={k} value={k}>{l}</SelectItem>)}</SelectContent></Select>}>
            <TimeSeriesChart data={series.data?.points ?? []} series={[{ key: 'value', label: id }]} shade={rec.data?.recessions ?? []} height={320} />
          </ChartCard>
        </div>
          <ChartCard title="Countries compared" description="Annual, percent" loading={countries.some((c) => c.isPending)}
            action={<Select value={indicator} onValueChange={(x) => setIndicator(x as Schema<'GlobalIndicator'>)}><SelectTrigger className="w-40"><SelectValue /></SelectTrigger><SelectContent>{INDICATORS.map(([k, l]) => <SelectItem key={k} value={k}>{l}</SelectItem>)}</SelectContent></Select>}>
            <TimeSeriesChart data={[...byYear.values()].sort((a, b) => String(a.date).localeCompare(String(b.date)))} kind="line" series={COUNTRIES.map((c) => ({ key: c, label: c }))} yFormat={(v) => `${v.toFixed(1)} %`} height={320} />
          </ChartCard>

          <ChartCard title="US trade with China" description="Goods, all products" freshness={trade.data?.freshness} loading={trade.isPending} error={trade.isError}>
            <StackedBars data={[...flows.values()]} x="year" stacked={false} series={[{ key: 'imports', label: 'Imports' }, { key: 'exports', label: 'Exports' }]} yFormat={fmt.usdCompact} height={300} />
          </ChartCard>

          <ChartCard className="lg:col-span-2" title="Factor returns" description="Growth of $1: market over cash, small vs big, value vs growth" freshness={factors.data?.freshness} loading={factors.isPending} error={factors.isError}>
            <TimeSeriesChart data={[...cum.values()]} kind="line" series={[{ key: 'MKT_RF', label: 'Market' }, { key: 'SMB', label: 'Size' }, { key: 'HML', label: 'Value' }]} yFormat={(v) => `$${v.toFixed(2)}`} shade={rec.data?.recessions ?? []} refY={1} height={320} />
          </ChartCard>
      </div>
    </div>
  )
}
