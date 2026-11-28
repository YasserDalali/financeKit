import type { ColumnDef } from '@tanstack/react-table'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { BarList } from '@/components/charts/BarList'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt, signClass } from '@/components/charts/format'
import { StackedBars } from '@/components/charts/StackedBars'
import { Timeline } from '@/components/charts/Timeline'
import { DataTable } from '@/components/DataTable'
import { Badge } from '@/components/ui/badge'
import { useSymbol } from '@/features/accounts/useAccountId'

export default function IntelPage() {
  const symbol = useSymbol()
  const p = { params: { path: { symbol } } }
  const ins = $api.useQuery('get', '/api/v1/intel/{symbol}/insiders', p)
  const inst = $api.useQuery('get', '/api/v1/intel/{symbol}/institutional', p)
  const fil = $api.useQuery('get', '/api/v1/intel/{symbol}/filings', p)
  const rec = $api.useQuery('get', '/api/v1/intel/{symbol}/recommendations', p)
  const next = $api.useQuery('get', '/api/v1/intel/{symbol}/next-earnings', p)

  const byMonth = new Map<string, { month: string; bought: number; sold: number }>()
  for (const t of ins.data?.trades ?? []) {
    const m = t.date.slice(0, 7), e = byMonth.get(m) ?? { month: m, bought: 0, sold: 0 }
    if (t.code === 'P') e.bought += t.shares; else if (t.code === 'S') e.sold -= t.shares
    byMonth.set(m, e)
  }
  const insiderCols: ColumnDef<Schema<'InsiderTradeDto'>>[] = [
    { accessorKey: 'date', header: 'Date', cell: ({ row }) => fmt.date(row.original.date) },
    { accessorKey: 'insider', header: 'Insider' },
    { accessorKey: 'role', header: 'Role', cell: ({ row }) => <span className="text-muted-foreground">{row.original.role ?? '—'}</span> },
    { accessorKey: 'code', header: 'Type', cell: ({ row }) => <Badge variant="outline" className={row.original.acquired ? 'border-positive/40 text-positive' : 'border-negative/40 text-negative'}>{row.original.code === 'P' ? 'Purchase' : row.original.code === 'S' ? 'Sale' : row.original.code}</Badge> },
    { accessorKey: 'shares', header: 'Shares', meta: { numeric: true }, cell: ({ row }) => fmt.compact(row.original.shares) },
    { accessorKey: 'price', header: 'Price', meta: { numeric: true }, cell: ({ row }) => fmt.usd(row.original.price) },
  ]
  const n = ins.data?.netShares90d

  return (
    <div className="grid gap-4 lg:grid-cols-3">
      <ChartCard info="insiders" title="Insider buying and selling" description={<>Net over 90 days: <span className={signClass(n)}>{n !== undefined ? `${n > 0 ? '+' : ''}${fmt.compact(n)} shares` : '—'}</span></>} className="lg:col-span-2" freshness={ins.data?.freshness} loading={ins.isPending} error={ins.isError}>
        <StackedBars data={[...byMonth.values()].reverse()} x="month" xFormat={fmt.month} series={[{ key: 'bought', label: 'Bought', color: 'var(--positive)' }, { key: 'sold', label: 'Sold', color: 'var(--negative)' }]} />
      </ChartCard>
      <ChartCard title="Next earnings" freshness={next.data?.freshness} loading={next.isPending} error={next.isError}>
        <div className="flex flex-1 flex-col justify-center">
          <p className="text-3xl font-medium">{next.data ? fmt.date(next.data.date) : '—'}</p>
          <p className="mt-1 text-sm text-muted-foreground">{next.data?.timing === 'bmo' ? 'Before market open' : next.data?.timing === 'amc' ? 'After market close' : ''}</p>
          {next.data && <p className="mt-3 text-sm">{Math.max(0, Math.ceil((new Date(next.data.date).getTime() - Date.now()) / 864e5))} days from today</p>}
        </div>
      </ChartCard>
      <ChartCard info="recommendations" title="Analyst recommendations" freshness={rec.data?.freshness} className="lg:col-span-2" loading={rec.isPending} error={rec.isError}>
        <StackedBars data={rec.data?.trends ?? []} x="month" xFormat={fmt.month} series={[
          { key: 'strongBuy', label: 'Strong buy', color: '#0E8A5F' }, { key: 'buy', label: 'Buy', color: '#7FC4A4' }, { key: 'hold', label: 'Hold', color: '#C2C7D0' },
          { key: 'sell', label: 'Sell', color: '#E8908E' }, { key: 'strongSell', label: 'Strong sell', color: 'var(--negative)' },
        ]} yFormat={(v) => String(v)} />
      </ChartCard>
      <ChartCard title="Filings" freshness={fil.data?.freshness} loading={fil.isPending} error={fil.isError}>
        <Timeline items={(fil.data?.filings ?? []).slice(0, 8).map((f) => ({ date: f.filed, title: f.form, detail: f.periodOfReport ? `Period ${fmt.date(f.periodOfReport)}` : f.accession, href: f.url }))} />
      </ChartCard>
      <ChartCard info="institutional" title="Top institutional holders" description="Latest 13F quarter, shares held" className="lg:col-span-3" freshness={inst.data?.freshness} loading={inst.isPending} error={inst.isError}>
        <BarList data={(inst.data?.holders ?? []).map((h) => ({ label: h.holder.slice(0, 14), value: h.shares, hint: `change ${h.changeShares !== null && h.changeShares !== undefined ? `${h.changeShares > 0 ? '+' : ''}${fmt.compact(h.changeShares)}` : '—'} · ${fmt.usdCompact(h.valueUsd)}` }))} format={fmt.compact} />
      </ChartCard>
      <ChartCard title="Insider trades" className="lg:col-span-3" loading={ins.isPending} error={ins.isError}>
        <DataTable columns={insiderCols} data={ins.data?.trades ?? []} searchable />
      </ChartCard>
    </div>
  )
}
