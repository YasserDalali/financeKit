import { useState } from 'react'
import { Link } from 'react-router'
import { $api } from '@/api/query'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt, signClass } from '@/components/charts/format'
import { TimeSeriesChart } from '@/components/charts/TimeSeriesChart'
import { StatGrid } from '@/components/StatGrid'
import { Segmented } from '@/components/Segmented'
import { useSymbol } from '@/features/accounts/useAccountId'

const RANGES = { '1M': 30, '6M': 182, '1Y': 365, '5Y': 1826 } as const

export default function SecurityOverviewPage() {
  const symbol = useSymbol()
  const [range, setRange] = useState<keyof typeof RANGES>('1Y')
  const from = new Date(Date.now() - RANGES[range] * 864e5).toISOString().slice(0, 10)
  const prices = $api.useQuery('get', '/api/v1/market/{symbol}/prices', { params: { path: { symbol }, query: { from } } })
  const profile = $api.useQuery('get', '/api/v1/market/{symbol}/profile', { params: { path: { symbol } } })
  const peers = $api.useQuery('get', '/api/v1/market/{symbol}/peers', { params: { path: { symbol } } })
  const fund = $api.useQuery('get', '/api/v1/market/funds/{symbol}/profile', { params: { path: { symbol } } }, { enabled: profile.data?.type === 'FUND' })
  const pts = prices.data?.points ?? []
  const change = pts.length > 1 ? pts.at(-1)!.close / pts[0].close - 1 : null

  return (
    <div className="grid grid-cols-1 gap-4 md:grid-cols-6 lg:grid-cols-12">
      <ChartCard title="Price" description={`Adjusted close · ${range} change ${fmt.signedPct(change)}`} className="md:col-span-6 lg:col-span-8" freshness={prices.data?.freshness} loading={prices.isPending} error={prices.isError}
        action={<Segmented value={range} options={Object.keys(RANGES) as (keyof typeof RANGES)[]} onChange={setRange} />}>
        <TimeSeriesChart data={pts} series={[{ key: 'close', label: symbol, color: change !== null && change < 0 ? 'var(--negative)' : 'var(--positive)' }]} yFormat={(v) => fmt.usd(v)} />
      </ChartCard>
      <ChartCard className="md:col-span-6 lg:col-span-4" title={profile.data?.name ?? symbol} freshness={profile.data?.freshness} loading={profile.isPending} error={profile.isError}>
        <StatGrid className="sm:grid-cols-2" items={[
          { label: 'Last close', value: fmt.usd(pts.at(-1)?.close) },
          { label: `${range} change`, value: fmt.signedPct(change), className: signClass(change) },
          { label: 'Type', value: profile.data?.type === 'FUND' ? 'Fund' : 'Stock' },
          { label: 'Sector', value: <span className="text-base">{(s => s && s.charAt(0).toUpperCase() + s.slice(1))(profile.data?.sector.replaceAll('_', ' ').toLowerCase())}</span> },
        ]} />
        <p className="mt-3 text-sm text-muted-foreground">{profile.data?.industry}</p>
        {fund.data && (<>
          <StatGrid className="mt-4 sm:grid-cols-3" items={[
            { label: 'Expense ratio', value: fmt.pct(fund.data.expenseRatio, 2) },
            { label: 'Dividend yield', value: fmt.pct(fund.data.dividendYield, 2) },
            { label: 'Style', value: <span className="text-base">{fund.data.style ?? '—'}</span> },
          ]} />
          {fund.data.expenseRatio === null && <p className="mt-2 text-xs text-muted-foreground">— Expense ratio has no data source yet.</p>}
        </>)}
      </ChartCard>
      <ChartCard title="Peers" freshness={peers.data?.freshness} className="md:col-span-6 lg:col-span-12" loading={peers.isPending} error={peers.isError} empty={!peers.data?.peers.length}>
        <div className="flex flex-wrap gap-2">
          {peers.data?.peers.map((p) => (
            <Link key={p.symbol} to={`/securities/${p.symbol}`} className="border px-3 py-2 text-sm hover:border-primary">
              <span className="font-medium">{p.symbol}</span> <span className="text-muted-foreground">{p.companyName}</span>
            </Link>
          ))}
        </div>
      </ChartCard>
    </div>
  )
}
