import { Link } from 'react-router'
import { $api } from '@/api/query'
import { useActiveAccount } from '@/app/account'
import { useMe } from '@/app/session'
import { ChartCard } from '@/components/charts/ChartCard'
import { Donut } from '@/components/charts/Donut'
import { fmt, signClass } from '@/components/charts/format'
import { TimeSeriesChart } from '@/components/charts/TimeSeriesChart'
import { DataNotices } from '@/components/DataNotices'
import { CompanyLogo } from '@/components/CompanyLogo'
import { KpiCard } from '@/components/KpiCard'
import { PageHeader } from '@/components/PageHeader'
import { TradingViewHeatmap } from '@/components/TradingViewHeatmap'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/skeleton'
import { EmptyAccounts } from '@/features/accounts/EmptyAccounts'

/** The selected account at a glance. With no accounts it offers to create one or try a test portfolio. */
export default function OverviewPage() {
  const me = useMe()
  const { account, isPending } = useActiveAccount()
  const accountId = account?.id ?? 0
  const q = { params: { path: { accountId } } }
  const on = { enabled: accountId > 0 }
  const portfolio = $api.useQuery('get', '/api/v1/accounts/{accountId}/portfolio', q, on)
  const pnl = $api.useQuery('get', '/api/v1/accounts/{accountId}/profit-loss', q, on)
  const risk = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk', q, on)
  const history = $api.useQuery('get', '/api/v1/accounts/{accountId}/value-history', q, on)
  const signals = $api.useQuery('get', '/api/v1/accounts/{accountId}/signals', q, on)

  const holdings = [...(portfolio.data?.holdings ?? [])].sort((a, b) => b.currentValue - a.currentValue)
  const earnings = (signals.data?.holdings ?? []).filter((h) => h.nextEarnings).sort((a, b) => a.nextEarnings!.date.localeCompare(b.nextEarnings!.date))
  const header = (
    <PageHeader serif docTitle="Overview" eyebrow={new Date().toLocaleDateString('en-US', { weekday: 'long', month: 'long', day: 'numeric' })}
      title={`Hello${me.data ? `, ${me.data.displayName.split(' ')[0]}` : ''}.`} description={account ? `${account.accountName} at a glance.` : 'Your portfolio at a glance.'} />
  )

  if (isPending) return <div className="space-y-6">{header}<Skeleton className="h-64" /></div>
  if (!account) return <div className="space-y-6">{header}<EmptyAccounts /></div>

  return (
    <div className="space-y-6">
      {header}
      <DataNotices notices={portfolio.data?.dataNotices} />
      {/* Bento: lead chart with KPI tiles stacked beside it, then thirds. */}
      <div className="grid grid-cols-1 gap-4 md:grid-cols-6 lg:grid-cols-12">
        <ChartCard info="valueHistory" title="Value over time" description="Last 12 months, against money put in" className="md:col-span-6 lg:col-span-8 lg:row-span-3" loading={history.isPending} error={history.isError}>
          <TimeSeriesChart data={history.data?.points ?? []} series={[{ key: 'totalValue', label: 'Value' }, { key: 'netInvested', label: 'Net invested', color: 'var(--muted-foreground)' }]} yFormat={fmt.usdCompact} height={300} />
        </ChartCard>
        <KpiCard className="md:col-span-2 lg:col-span-4" info="totalValue" label="Total value" value={fmt.usd(portfolio.data?.totalAccountValue)} hint={`${holdings.length} holdings plus ${fmt.usd(portfolio.data?.cashBalance)} cash`} />
        <KpiCard className="md:col-span-2 lg:col-span-4" info="profitLoss" label="Profit and loss" value={<span className={signClass(pnl.data?.totalProfitLoss)}>{fmt.signedUsd(pnl.data?.totalProfitLoss)}</span>} hint="Since purchase" />
        <KpiCard className="md:col-span-2 lg:col-span-4" info="riskScore" label="Risk score" value={risk.data?.score ?? '—'} hint={risk.data ? `${risk.data.level.replace('_', ' ').toLowerCase()} risk · 0 = calm, 100 = very risky` : '0 = calm, 100 = very risky'} />
        <ChartCard className="md:col-span-3 lg:col-span-4" title="Allocation" description="By holding, with cash" loading={portfolio.isPending} error={portfolio.isError}>
          <Donut data={[...holdings.slice(0, 6).map((h) => ({ name: h.symbol, value: h.currentValue })),
            ...(holdings.length > 6 ? [{ name: 'Other', value: holdings.slice(6).reduce((t, h) => t + h.currentValue, 0) }] : []),
            { name: 'Cash', value: portfolio.data?.cashBalance ?? 0 }]} center={fmt.usdCompact(portfolio.data?.totalAccountValue)} centerLabel="total" />
        </ChartCard>
        <ChartCard className="md:col-span-3 lg:col-span-4" title="Largest holdings" description="Top 5 by value" action={<Link to={`/accounts/${account.id}`} className="text-sm text-primary hover:underline">All holdings</Link>} loading={portfolio.isPending} error={portfolio.isError}>
          <ul className="divide-y">
            {holdings.slice(0, 5).map((h) => (
              <li key={h.symbol} className="flex items-center justify-between gap-3 py-2.5 text-sm">
                <Link to={`/securities/${h.symbol}`} className="inline-flex min-w-0 items-center gap-2 font-medium hover:text-primary"><CompanyLogo symbol={h.symbol} name={h.name} url={h.logoUrl} size={20} />{h.symbol}</Link>
                <span className="flex items-center gap-3"><span className="tabular-nums">{fmt.usd(h.currentValue)}</span><Badge variant="outline" className="min-w-14 justify-center tabular-nums">{fmt.pct(portfolio.data ? h.currentValue / portfolio.data.totalAccountValue : null, 0)}</Badge></span>
              </li>
            ))}
          </ul>
        </ChartCard>
        <ChartCard className="md:col-span-6 lg:col-span-4" title="Upcoming earnings" description="Holdings reporting in the next 30 days" empty={!earnings.length} loading={signals.isPending} error={signals.isError}>
          <ul className="divide-y">
            {earnings.slice(0, 6).map((h) => (
              <li key={h.symbol} className="flex justify-between py-2.5 text-sm">
                <Link to={`/securities/${h.symbol}`} className="font-medium hover:text-primary">{h.symbol}</Link>
                <span className="text-muted-foreground">{fmt.date(h.nextEarnings!.date)} · {h.nextEarnings!.timing === 'bmo' ? 'before open' : 'after close'}</span>
              </li>
            ))}
          </ul>
          {earnings.length < 4 && <p className="mt-auto pt-4 text-xs text-muted-foreground">No other holding reports in the next 30 days.</p>}
        </ChartCard>
      </div>
      <ChartCard title="S&P 500 today" description="Tile size = market cap, colour = price change. Data and widget from TradingView.">
        <TradingViewHeatmap />
      </ChartCard>
    </div>
  )
}
