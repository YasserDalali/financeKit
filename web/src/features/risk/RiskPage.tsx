import { useEffect, useState } from 'react'
import { $api } from '@/api/query'
import { BarList } from '@/components/charts/BarList'
import { ChartCard } from '@/components/charts/ChartCard'
import { Donut } from '@/components/charts/Donut'
import { FanChart } from '@/components/charts/FanChart'
import { fmt, signClass } from '@/components/charts/format'
import { Gauge } from '@/components/charts/Gauge'
import { Heatmap } from '@/components/charts/Heatmap'
import { Meter } from '@/components/charts/Meter'
import { StackedBars } from '@/components/charts/StackedBars'
import { TimeSeriesChart } from '@/components/charts/TimeSeriesChart'
import { DataNotices } from '@/components/DataNotices'
import { Segmented } from '@/components/Segmented'
import { StatGrid } from '@/components/StatGrid'
import { Card, CardContent } from '@/components/ui/card'
import { InfoTip } from '@/components/InfoTip'
import { ArrowRight, Check } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { useAccountId } from '@/features/accounts/useAccountId'
import { dismissedKey } from '@/features/risk-profile/labels'
import { RiskFitCard } from '@/features/risk-profile/RiskFitCard'
import { usePersisted } from '@/lib/persisted'

const SECTIONS = [
  ['fit', 'Fit'], ['score', 'Score'], ['market', 'Beta & alpha'], ['correlation', 'Correlation'], ['drawdown', 'Drawdown'], ['sector', 'Sector'],
  ['factor', 'Factor'], ['geography', 'Geography'], ['montecarlo', 'Monte Carlo'],
] as const
type Section = (typeof SECTIONS)[number][0]
const LEVELS = ['LOW', 'MEDIUM', 'HIGH', 'VERY_HIGH'] as const
const HORIZONS = [{ value: '21', label: '1M' }, { value: '126', label: '6M' }, { value: '252', label: '1Y' }, { value: '756', label: '3Y' }, { value: '1260', label: '5Y' }] as const
const FACTOR_LABEL: Record<string, string> = { MKT_RF: 'Market', SMB: 'Size (small)', HML: 'Value' }
const label = (s: string) => s.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())

function SectionTitle({ children }: { children: string }) {
  return <h2 className="col-span-full border-b pt-2 pb-1 text-sm font-medium tracking-wide text-muted-foreground uppercase">{children}</h2>
}

export default function RiskPage() {
  const accountId = useAccountId()
  // Store what is hidden, not what is shown, so sections added later appear by default.
  const [hidden, setHidden] = usePersisted<Section[]>('finrisk.risk.hidden', [])
  const shown = SECTIONS.map(([k]) => k).filter((k) => !hidden.includes(k))
  const setShown = (v: Section[]) => setHidden(SECTIONS.map(([k]) => k).filter((k) => !v.includes(k)))
  const [horizon, setHorizon] = useState<string>('252')
  const on = (s: Section) => shown.includes(s)
  const [, setParams] = useSearchParams()
  const openWizard = () => setParams((p) => { const n = new URLSearchParams(p); n.set('wizard', '1'); return n }, { replace: true })
  const profile = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk-profile', { params: { path: { accountId } } }, { retry: false })
  // First visit without a profile: offer the wizard once. Skipping is remembered per account.
  useEffect(() => {
    let skipped = false
    try { skipped = localStorage.getItem(dismissedKey(accountId)) === '1' } catch { /* ignore */ }
    if (profile.error?.code === 'NOT_FOUND' && !skipped) openWizard()
  }, [profile.error, accountId]) // eslint-disable-line react-hooks/exhaustive-deps
  const p = { params: { path: { accountId } } }
  const risk = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk', p, { enabled: on('score') })
  const rc = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk-contributions', p, { enabled: on('score') })
  const beta = $api.useQuery('get', '/api/v1/accounts/{accountId}/beta', p, { enabled: on('market') })
  const alpha = $api.useQuery('get', '/api/v1/accounts/{accountId}/alpha', p, { enabled: on('market') })
  const corr = $api.useQuery('get', '/api/v1/accounts/{accountId}/correlation', p, { enabled: on('correlation') })
  const dd = $api.useQuery('get', '/api/v1/accounts/{accountId}/drawdown', p, { enabled: on('drawdown') })
  const down = $api.useQuery('get', '/api/v1/accounts/{accountId}/downside', p, { enabled: on('drawdown') })
  const sectors = $api.useQuery('get', '/api/v1/accounts/{accountId}/sector-exposure', p, { enabled: on('sector') })
  const div = $api.useQuery('get', '/api/v1/accounts/{accountId}/diversification', p, { enabled: on('sector') })
  const factor = $api.useQuery('get', '/api/v1/accounts/{accountId}/factor-exposure', p, { enabled: on('factor') })
  const geo = $api.useQuery('get', '/api/v1/accounts/{accountId}/geography', p, { enabled: on('geography') })
  const mc = $api.useQuery('get', '/api/v1/accounts/{accountId}/monte-carlo', { params: { path: { accountId }, query: { horizonDays: Number(horizon), paths: 5000 } } }, { enabled: on('montecarlo'), placeholderData: (prev) => prev })

  const byLevel = LEVELS.map((l) => ({ level: label(l), weight: (risk.data?.breakdown ?? []).filter((b) => b.riskLevel === l).reduce((t, b) => t + b.weight, 0) }))
  const factorNames = factor.data?.factors.map((f) => f.factor) ?? []

  return (
    <div className="space-y-6">
      <Card className="sticky top-0 z-20 py-3">
        <CardContent className="flex flex-wrap items-center gap-3">
          <span className="text-sm text-muted-foreground">Show</span>
          <ToggleGroup type="multiple" variant="outline" size="sm" value={shown} onValueChange={(v) => setShown(v as Section[])} className="flex-wrap">
            {SECTIONS.map(([k, l]) => <ToggleGroupItem key={k} value={k} className="min-w-24 text-muted-foreground data-[state=on]:border-foreground/30 data-[state=on]:bg-accent data-[state=on]:text-foreground"><Check className="hidden group-data-[state=on]/toggle:block" />{l}</ToggleGroupItem>)}
          </ToggleGroup>
          <button className="ml-auto text-sm text-primary hover:underline" onClick={() => setShown(shown.length === SECTIONS.length ? [] : SECTIONS.map(([k]) => k))}>{shown.length === SECTIONS.length ? 'Hide all' : 'Show all'}</button>
        </CardContent>
      </Card>
      <DataNotices notices={risk.data?.dataNotices} />

      <div className="grid gap-4 lg:grid-cols-3">
        {on('fit') && <RiskFitCard accountId={accountId} onStart={openWizard} />}

        {on('score') && <>
          <SectionTitle>Score</SectionTitle>
          <ChartCard info="riskScore" title="Risk score" description={risk.data ? `${label(risk.data.level)} risk · ${risk.data.strategy.toLowerCase()} model` : undefined} loading={risk.isPending} error={risk.isError}>
            <Gauge good="low" value={risk.data?.score ?? null} label="Risk score" caption="out of 100" />
          </ChartCard>
          <ChartCard title="Weight by risk level" loading={risk.isPending} error={risk.isError}>
            {/* One series per level so each bar takes its level's colour: green (low) → gray → red (very high). */}
            <StackedBars data={byLevel.map((r, i) => ({ level: r.level, [LEVELS[i]]: r.weight }))} x="level" yFormat={(v) => fmt.pct(v, 0)}
              series={LEVELS.map((l, i) => ({ key: l, label: label(l), color: ['#0E8A5F', '#A3A9B5', '#E8908E', '#C8322F'][i] }))} />
          </ChartCard>
          <ChartCard info="riskContributors" title="Risk contributors" description="Share of money vs share of volatility" className="lg:col-span-2" loading={rc.isPending} error={rc.isError}>
            <StackedBars stacked={false} x="symbol" yFormat={(v) => fmt.pct(v, 0)} height={220}
              data={(rc.data?.contributions ?? []).map((c) => ({ symbol: c.symbol, money: c.weight, risk: c.riskShare }))}
              series={[{ key: 'money', label: 'Share of money', color: 'var(--chart-3)' }, { key: 'risk', label: 'Share of risk' }]} />
          </ChartCard>
          <ChartCard info="volatility" title="Volatility by holding" description="Annualised, last 90 days" loading={risk.isPending} error={risk.isError}>
            <BarList data={(risk.data?.breakdown ?? []).map((b) => ({ label: b.symbol, value: b.volatility, hint: label(b.riskLevel) }))} format={(v) => fmt.pct(v)} />
          </ChartCard>
        </>}

        {on('market') && <>
          <SectionTitle>Beta &amp; alpha</SectionTitle>
          <ChartCard info="beta" title="Beta by holding" description={`Portfolio beta ${fmt.num(beta.data?.portfolioBeta)} vs ${beta.data?.benchmark ?? 'SPY'}`} className="lg:col-span-2" loading={beta.isPending} error={beta.isError}>
            <BarList data={(beta.data?.holdings ?? []).map((h) => ({ label: h.symbol, value: h.beta, hint: `weight ${fmt.pct(h.weight)}` }))} refX={1} refLabel="1.0" above="worse" />
          </ChartCard>
          <ChartCard info="alpha" title="Alpha" description="Return beyond what beta explains, 12 months" loading={alpha.isPending} error={alpha.isError}>
            <StatGrid className="sm:grid-cols-2" items={[
              { info: 'alpha', label: 'Alpha', value: fmt.signedPct(alpha.data?.alpha), className: signClass(alpha.data?.alpha) },
              { label: 'Beta', value: fmt.num(alpha.data?.beta) },
              { label: 'Portfolio', value: fmt.signedPct(alpha.data?.portfolioReturn), className: signClass(alpha.data?.portfolioReturn) },
              { label: alpha.data?.benchmark ?? 'Benchmark', value: fmt.signedPct(alpha.data?.benchmarkReturn), className: signClass(alpha.data?.benchmarkReturn) },
            ]} />
          </ChartCard>
        </>}

        {on('correlation') && <>
          <SectionTitle>Correlation</SectionTitle>
          <ChartCard info="correlation" title="How holdings move together" description={`Average pairwise ${fmt.num(corr.data?.averagePairwiseCorrelation)}; 1 = together, -1 = opposite`} className="lg:col-span-3" loading={corr.isPending} error={corr.isError}>
            <Heatmap labels={corr.data?.symbols ?? []} matrix={corr.data?.matrix ?? []} />
          </ChartCard>
        </>}

        {on('drawdown') && <>
          <SectionTitle>Drawdown</SectionTitle>
          <ChartCard info="drawdown" title="Underwater curve" description="Fall from the running peak" className="lg:col-span-2" loading={dd.isPending} error={dd.isError}>
            <TimeSeriesChart data={dd.data?.series ?? []} series={[{ key: 'drawdown', label: 'Drawdown', color: 'var(--negative)' }]} yFormat={(v) => fmt.pct(v, 0)} domain={['auto', 0]} />
          </ChartCard>
          <ChartCard info="downside" title="Downside" loading={down.isPending || dd.isPending}>
            <StatGrid className="sm:grid-cols-2" items={[
              { info: 'drawdown', label: 'Max drawdown', value: fmt.pct(dd.data?.maxDrawdown), className: 'text-negative' },
              { label: 'Current', value: fmt.pct(dd.data?.currentDrawdown) },
              { info: 'downside', label: 'Sortino', value: fmt.num(down.data?.sortinoRatio) },
              { label: 'Downside dev.', value: fmt.pct(down.data?.downsideDeviation) },
              { label: 'Downside beta', value: fmt.num(down.data?.downsideBeta) },
              { label: 'Worst day', value: fmt.pct(down.data?.worstDay), className: 'text-negative' },
            ]} />
          </ChartCard>
          <ChartCard title="Max drawdown by holding" className="lg:col-span-3" loading={dd.isPending} error={dd.isError}>
            <BarList signed sort={false} data={[...(dd.data?.holdings ?? [])].sort((a, b) => (a.maxDrawdown ?? 0) - (b.maxDrawdown ?? 0)).map((h) => ({ label: h.symbol, value: h.maxDrawdown }))} format={(v) => fmt.pct(v)} />
          </ChartCard>
        </>}

        {on('sector') && <>
          <SectionTitle>Sector</SectionTitle>
          <ChartCard info="sector" title="Sector exposure" className="lg:col-span-2" loading={sectors.isPending} error={sectors.isError}>
            <BarList data={(sectors.data?.sectors ?? []).map((s) => ({ label: label(s.sector), value: s.weight, hint: s.symbols.join(', ') }))} format={(v) => fmt.pct(v)} />
          </ChartCard>
          <ChartCard info="diversification" title="Diversification" loading={div.isPending} error={div.isError}>
            <Gauge good="high" value={div.data?.score ?? null} label="Diversification" caption="out of 100" />
            <div className="mt-2 space-y-3">
              <Meter label="Concentration (HHI)" value={div.data?.hhiIndex ?? 0} display={fmt.num(div.data?.hhiIndex, 3)} />
              <Donut height={180} data={(div.data?.assetTypeBreakdown ?? []).map((a) => ({ name: a.assetType, value: a.value }))} />
            </div>
          </ChartCard>
        </>}

        {on('factor') && <>
          <SectionTitle>Factor</SectionTitle>
          <ChartCard info="factor" title="Factor loadings" description={factor.data ? `${factor.data.model}, ${factor.data.months} months · R² ${fmt.num(factor.data.rSquared)} · monthly alpha ${fmt.signedPct(factor.data.alpha, 2)}` : undefined} loading={factor.isPending} error={factor.isError}>
            <BarList signed sort={false} data={(factor.data?.factors ?? []).map((f) => ({ label: FACTOR_LABEL[f.factor] ?? f.factor, value: f.beta, hint: `t-stat ${fmt.num(f.tStat, 1)}` }))} refX={0} />
            <p className="mt-2 text-xs text-muted-foreground">Market above 1 = more market risk. Negative size = tilted to large caps. Negative value = tilted to growth.</p>
          </ChartCard>
          <ChartCard title="Loadings by holding" className="lg:col-span-2" loading={factor.isPending} error={factor.isError}>
            <Heatmap labels={(factor.data?.holdings ?? []).map((h) => h.symbol)} columns={factorNames.map((f) => FACTOR_LABEL[f] ?? f)}
              matrix={(factor.data?.holdings ?? []).map((h) => factorNames.map((f) => h.loadings.find((l) => l.factor === f)?.beta ?? null))} min={-1.5} max={1.5} scheme="neutral" />
          </ChartCard>
        </>}

        {on('geography') && <>
          <SectionTitle>Geography</SectionTitle>
          <ChartCard title="By region" loading={geo.isPending} error={geo.isError}>
            <Donut data={(geo.data?.regions ?? []).map((r) => ({ name: r.region, value: r.weight }))} format={(v) => fmt.pct(v)} />
          </ChartCard>
          <ChartCard info="geography" title="By country" description={geo.data ? `Company domicile from SEC filings, through ETFs only where holdings are known · ${fmt.pct(geo.data.unresolvedWeight)} unknown` : undefined} className="lg:col-span-2" loading={geo.isPending} error={geo.isError}>
            <BarList data={(geo.data?.countries ?? []).map((c) => ({ label: c.country?.slice(0, 14) ?? 'Unknown', value: c.weight, hint: c.region ? `${c.region} · ${fmt.usd(c.value)}` : 'Domicile not found; not guessed' }))} format={(v) => fmt.pct(v)} />
          </ChartCard>
        </>}


        <Link to="/xray" className="group lg:col-span-3">
          <Card className="flex-row items-center justify-between gap-4 px-5 transition-colors group-hover:border-primary">
            <div>
              <p className="flex items-center gap-1.5 text-[15px] font-medium">What you really own <InfoTip term="lookThrough" /></p>
              <p className="text-[13px] text-muted-foreground">Look-through, fund overlap, fees and rebalance ideas live in X-Ray.</p>
            </div>
            <ArrowRight className="size-5 text-muted-foreground transition-transform duration-300 ease-[var(--ease-expo)] group-hover:translate-x-1 group-hover:text-primary" />
          </Card>
        </Link>

        {on('montecarlo') && <>
          <SectionTitle>Monte Carlo</SectionTitle>
          <ChartCard info="monteCarlo" title="Possible paths of your holdings" description={mc.data ? `${fmt.compact(mc.data.paths)} simulated paths from historical returns` : undefined} className="lg:col-span-2" loading={mc.isPending} error={mc.isError}
            action={<Segmented value={horizon} options={HORIZONS} onChange={setHorizon} />}>
            {mc.data && <FanChart bands={mc.data.bands} start={mc.data.startValue} />}
          </ChartCard>
          <ChartCard info="var95" title="At the horizon" loading={mc.isPending} error={mc.isError}>
            <StatGrid className="sm:grid-cols-2" items={[
              { label: 'Holdings today', value: fmt.usdCompact(mc.data?.startValue) },
              { label: 'Expected value', value: fmt.usdCompact(mc.data?.expectedValue) },
              { info: 'var95', label: 'Value at Risk (95 %)', value: fmt.pct(mc.data?.var95), className: 'text-negative' },
              { label: 'Expected shortfall', value: fmt.pct(mc.data?.cvar95), className: 'text-negative' },
              { label: 'Chance of a loss', value: fmt.pct(mc.data?.probabilityOfLoss, 0) },
              { label: 'Median outcome', value: fmt.usdCompact(mc.data?.bands.at(-1)?.p50) },
            ]} />
          </ChartCard>
        </>}
      </div>
    </div>
  )
}
