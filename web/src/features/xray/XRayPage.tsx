import { useMemo, useState } from 'react'
import { Link } from 'react-router'
import { useQueries } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { useActiveAccount } from '@/app/account'
import { BarList } from '@/components/charts/BarList'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt, signClass } from '@/components/charts/format'
import { Meter } from '@/components/charts/Meter'
import { StackedBars } from '@/components/charts/StackedBars'
import { DataNotices } from '@/components/DataNotices'
import { DataTable } from '@/components/DataTable'
import { CompanyLogo } from '@/components/CompanyLogo'
import { PageHeader } from '@/components/PageHeader'
import { StatGrid } from '@/components/StatGrid'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Slider } from '@/components/ui/slider'
import { useDebounced } from '@/lib/debounce'
import { ideas, metrics } from './ideas'

type Pos = Schema<'PositionInput'>
type Exposure = Schema<'LookThroughExposure'>
const label = (s: string) => s.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())

/** Portfolio X-Ray: read-only analysis of the selected account — what you really own through funds, what it costs and how to simplify it. Positions are edited in Account settings. */
export default function XRayPage() {
  const { account } = useActiveAccount()
  const accountId = account?.id ?? 0
  const portfolio = $api.useQuery('get', '/api/v1/accounts/{accountId}/portfolio', { params: { path: { accountId } } }, { enabled: accountId > 0 })
  const positions = useMemo<Pos[]>(() => (portfolio.data?.holdings ?? []).map((h) => ({ symbol: h.symbol, value: Math.round(h.currentValue) })), [portfolio.data])
  const [taxRate, setTaxRate] = useState(0.15)

  const valid = positions.filter((p) => p.symbol && p.value > 0)
  const body = useDebounced(useMemo(() => ({ positions: valid, taxRate, benchmark: 'VT' }), [JSON.stringify(valid), taxRate]), 300)
  const analysis = $api.useQuery('post', '/api/v1/portfolios/analyze', { body }, { enabled: body.positions.length > 0, placeholderData: (p) => p })
  const a = analysis.data

  const list = a ? ideas(body.positions, a) : []
  const after = useQueries({ queries: list.map((i) => $api.queryOptions('post', '/api/v1/portfolios/analyze', { body: { positions: i.positions, taxRate, benchmark: 'VT' } })) })

  const total = valid.reduce((t, p) => t + p.value, 0)
  const top10 = a?.exposures.slice(0, 10).reduce((t, e) => t + e.effectiveWeight, 0)

  const exposureCols: ColumnDef<Exposure>[] = [
    { accessorKey: 'symbol', header: 'Security', cell: ({ row }) => <span className="inline-flex items-center gap-2 font-medium"><CompanyLogo symbol={row.original.symbol} name={row.original.name} size={20} />{row.original.symbol}</span> },
    { accessorKey: 'name', header: 'Name', cell: ({ row }) => <span className="text-muted-foreground">{row.original.name}</span> },
    { accessorKey: 'effectiveWeight', header: 'True weight', meta: { numeric: true }, cell: ({ row }) => fmt.pct(row.original.effectiveWeight, 2) },
    { accessorKey: 'directWeight', header: 'Direct', meta: { numeric: true }, cell: ({ row }) => fmt.pct(row.original.directWeight, 2) },
    { accessorKey: 'viaEtfWeight', header: 'Through funds', meta: { numeric: true }, cell: ({ row }) => fmt.pct(row.original.viaEtfWeight, 2) },
    { id: 'routes', header: 'How you own it', enableSorting: false, cell: ({ row }) => (
      <span className="text-xs text-muted-foreground">{[row.original.directWeight > 0 ? 'direct' : null, ...row.original.sources.map((s) => `${s.etf} ${fmt.pct(s.weight, 2)}`)].filter(Boolean).join(' · ')}</span>
    ) },
  ]

  return (
    <div className="space-y-6">
      <PageHeader title="X-Ray" eyebrow={account?.accountName} description={`What you really own through your funds, what it costs, and how to simplify it. ${valid.length} positions · ${fmt.usd(total)}.`}
        actions={account && <Button variant="outline" asChild><Link to={`/accounts/${account.id}/settings`}>Edit positions</Link></Button>} />

      <DataNotices notices={a?.dataNotices} />
      <StatGrid className="sm:grid-cols-3 lg:grid-cols-6" items={[
        { label: 'Securities you own', value: a ? a.exposures.length : '…' },
        { info: 'lookThrough', label: 'Top 10 concentration', value: fmt.pct(top10) },
        { label: 'Identified coverage', value: fmt.pct(a?.identifiedCoverage) },
        { info: 'volatility', label: 'Volatility', value: fmt.pct(a?.volatility) },
        { info: 'beta', label: `Beta vs ${a?.benchmark ?? 'VT'}`, value: fmt.num(a?.beta) },
        { label: 'Annual fees', value: fmt.usd(a?.costs.annualCost) },
      ]} />

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
        <ChartCard info="lookThrough" title="Largest underlying exposures" description="Direct holdings plus what your funds hold" className="lg:col-span-8" loading={analysis.isPending} error={analysis.isError}>
          <StackedBars data={(a?.exposures ?? []).slice(0, 12).map((e) => ({ symbol: e.symbol, direct: e.directWeight, funds: e.viaEtfWeight }))} x="symbol"
            series={[{ key: 'direct', label: 'Direct' }, { key: 'funds', label: 'Through funds', color: 'var(--chart-3)' }]} yFormat={(v) => fmt.pct(v, 0)} />
        </ChartCard>
        <ChartCard className="lg:col-span-4" info="overlap" title="Most redundant pairs" description="Share of holdings two positions have in common. Overlap is not correlation." loading={analysis.isPending} error={analysis.isError} empty={!a?.overlaps.length}>
          <div className="space-y-4">{(a?.overlaps ?? []).slice(0, 6).map((o) => <Meter key={`${o.etfA}${o.etfB}`} label={`${o.etfA} × ${o.etfB}`} value={o.overlap} display={fmt.pct(o.overlap, 0)} />)}</div>
        </ChartCard>
      </div>

      <ChartCard info="lookThrough" title="Ownership routes" description="Every security you own and how you own it" loading={analysis.isPending} error={analysis.isError}>
        <DataTable columns={exposureCols} data={a?.exposures ?? []} searchable />
      </ChartCard>

      {/* Bento: exposure thirds on top, risk contributors under them, fees as a tall tile on the right. */}
      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-12">
        <ChartCard className="lg:col-span-4" info="sector" title="Sector exposure" description="Through funds, identified holdings only" loading={analysis.isPending} error={analysis.isError}>
          <BarList data={(a?.sectors ?? []).map((s) => ({ label: label(s.sector), value: s.weight }))} format={(v) => fmt.pct(v)} />
        </ChartCard>
        <ChartCard className="lg:col-span-4" info="geography" title="Country exposure" description="Company domicile from SEC filings; unknown is shown, not guessed" loading={analysis.isPending} error={analysis.isError}>
          <BarList data={(a?.countries ?? []).map((c) => ({ label: c.country ?? 'Unknown', value: c.weight, hint: c.region ?? 'Domicile not found; not guessed' }))} format={(v) => fmt.pct(v)} />
        </ChartCard>
        <ChartCard className="md:col-span-2 lg:col-span-8 lg:row-start-2" info="riskContributors" title="Risk contributors" description="Share of money vs share of volatility; bars far apart mean outsized risk" loading={analysis.isPending} error={analysis.isError}>
          <StackedBars stacked={false} data={(a?.riskContributors ?? []).map((r) => ({ symbol: r.symbol, weight: r.weight, risk: r.riskShare }))} x="symbol"
            series={[{ key: 'weight', label: 'Share of money', color: 'var(--chart-3)' }, { key: 'risk', label: 'Share of risk' }]} yFormat={(v) => fmt.pct(v, 0)} />
        </ChartCard>
        <ChartCard className="md:col-span-2 lg:col-span-4 lg:row-span-2 lg:row-start-1 lg:col-start-9" info="fees" title="Fees and tax drag" description="Tax rate is an assumption, not your tax situation" loading={analysis.isPending} error={analysis.isError}>
          <div className="mb-4 space-y-2">
            <div className="flex justify-between text-sm"><span>Illustrative tax rate on dividends</span><span className="tabular-nums">{fmt.pct(taxRate, 0)}</span></div>
            <Slider min={0} max={0.5} step={0.01} value={[taxRate]} onValueChange={([v]) => setTaxRate(v)} />
          </div>
          <StatGrid className="sm:grid-cols-2" items={[
            { label: 'Weighted expense ratio', value: fmt.pct(a?.costs.weightedExpenseRatio, 2) },
            { label: 'Annual fees', value: fmt.usd(a?.costs.annualCost) },
            { label: 'Dividend yield', value: fmt.pct(a?.costs.portfolioYield, 2) },
            { label: 'Annual income', value: fmt.usd(a?.costs.annualIncome) },
            { label: 'Tax drag', value: fmt.pct(a?.costs.taxDrag, 2), className: 'text-negative' },
            { label: 'Tax per year', value: fmt.usd(a && a.costs.taxDrag !== null && a.costs.taxDrag !== undefined ? a.costs.taxDrag * a.totalValue : null), className: 'text-negative' },
          ]} />
          {a && (a.costs.weightedExpenseRatio === null || a.costs.weightedExpenseRatio === undefined) && (
            <p className="mt-3 text-xs text-muted-foreground">— Expense ratios have no data source yet, so fees are not shown.</p>
          )}
        </ChartCard>
      </div>

      <div className="space-y-3">
        <h2 className="text-lg font-medium">Rebalance ideas</h2>
        {!list.length && <p className="text-sm text-muted-foreground">Nothing obvious to simplify in this portfolio.</p>}
        <div className="grid gap-4 lg:grid-cols-3">
          {list.map((idea, i) => {
            const b = metrics(a), x = metrics(after[i]?.data)
            const row = (name: string, k: keyof NonNullable<typeof b>, f: (v: number | null) => string) => {
              const d = b && x && b[k] !== null && x[k] !== null ? (x[k] as number) - (b[k] as number) : null
              return { label: name, value: <>{f(x?.[k] ?? null)} <span className={`text-sm ${signClass(d === null ? null : -d)}`}>{d === null ? '' : `${d > 0 ? '+' : ''}${f(d)}`}</span></> }
            }
            return (
              <Card key={idea.id}>
                <CardHeader><CardTitle className="font-medium">{idea.title}</CardTitle><CardDescription>{idea.why}</CardDescription></CardHeader>
                <CardContent>
                  <p className="mb-2 text-xs text-muted-foreground uppercase">Measured after the change</p>
                  <StatGrid className="sm:grid-cols-2" items={[
                    row('Volatility', 'volatility', (v) => fmt.pct(v)), row('Top 10', 'top10', (v) => fmt.pct(v)),
                    row('Max overlap', 'maxOverlap', (v) => fmt.pct(v, 0)), row('Annual fees', 'annualCost', (v) => fmt.usd(v)),
                  ]} />
                </CardContent>
              </Card>
            )
          })}
        </div>
      </div>
    </div>
  )
}
