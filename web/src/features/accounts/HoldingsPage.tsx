import { useState } from 'react'
import { useQueries } from '@tanstack/react-query'
import { Link } from 'react-router'
import type { ColumnDef } from '@tanstack/react-table'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { BarList } from '@/components/charts/BarList'
import { ChartCard } from '@/components/charts/ChartCard'
import { Donut } from '@/components/charts/Donut'
import { fmt, signClass } from '@/components/charts/format'
import { RatingBar } from '@/components/charts/RatingBar'
import { Sparkline } from '@/components/charts/Sparkline'
import { InfoTip } from '@/components/InfoTip'
import { CompanyLogo } from '@/components/CompanyLogo'
import { KpiCard } from '@/components/KpiCard'
import { TimeSeriesChart } from '@/components/charts/TimeSeriesChart'
import { DataNotices } from '@/components/DataNotices'
import { DataTable } from '@/components/DataTable'
import { Badge } from '@/components/ui/badge'
import { AddHoldingDialog, CsvImport, RemoveHoldingButton } from './editing'
import { useAccountId } from './useAccountId'

type Row = Schema<'Holding'> & { weight: number; profitLoss?: number; profitLossPercent?: number; spark: number[]; signal?: Schema<'HoldingSignals'> }

export default function HoldingsPage() {
  const accountId = useAccountId()
  const path = { params: { path: { accountId } } }
  const portfolio = $api.useQuery('get', '/api/v1/accounts/{accountId}/portfolio', path)
  const pnl = $api.useQuery('get', '/api/v1/accounts/{accountId}/profit-loss', path)
  const history = $api.useQuery('get', '/api/v1/accounts/{accountId}/value-history', path)
  const signals = $api.useQuery('get', '/api/v1/accounts/{accountId}/signals', path)
  const [page, setPage] = useState(0)
  const tx = $api.useQuery('get', '/api/v1/accounts/{accountId}/transactions', { params: { path: { accountId }, query: { page, size: 10 } } })

  const holdings = portfolio.data?.holdings ?? []
  const from = new Date(Date.now() - 90 * 864e5).toISOString().slice(0, 10)
  const sparks = useQueries({ queries: holdings.map((h) => $api.queryOptions('get', '/api/v1/market/{symbol}/prices', { params: { path: { symbol: h.symbol }, query: { from } } })) })

  const total = portfolio.data?.totalHoldingsValue ?? 0
  const rows: Row[] = holdings.map((h, i) => {
    const p = pnl.data?.holdings.find((x) => x.symbol === h.symbol)
    return { ...h, weight: total ? h.currentValue / total : 0, profitLoss: p?.profitLoss, profitLossPercent: p?.profitLossPercent, spark: sparks[i]?.data?.points.map((x) => x.close) ?? [], signal: signals.data?.holdings.find((x) => x.symbol === h.symbol) }
  })

  const columns: ColumnDef<Row>[] = [
    { accessorKey: 'symbol', header: 'Holding', cell: ({ row }) => (
      <Link to={`/securities/${row.original.symbol}`} className="group/h flex min-w-0 items-center gap-2.5">
        <CompanyLogo symbol={row.original.symbol} name={row.original.name} url={row.original.logoUrl} size={24} />
        <span className="min-w-0"><span className="block font-medium group-hover/h:text-primary">{row.original.symbol}</span>
          <span className="block max-w-48 truncate text-xs text-muted-foreground">{row.original.name} · {row.original.assetType === 'ETF' ? 'Fund' : 'Stock'}</span></span>
      </Link>
    ) },
    { id: 'trend', header: '90 days', enableSorting: false, cell: ({ row }) => <Sparkline values={row.original.spark} /> },
    { accessorKey: 'quantity', header: 'Qty', meta: { numeric: true } },
    { accessorKey: 'currentPrice', header: 'Price', meta: { numeric: true }, cell: ({ row }) => fmt.usd(row.original.currentPrice) },
    { accessorKey: 'currentValue', header: 'Value', meta: { numeric: true }, cell: ({ row }) => fmt.usd(row.original.currentValue) },
    { accessorKey: 'weight', header: 'Weight', meta: { numeric: true }, cell: ({ row }) => (
      <div className="ml-auto flex w-28 items-center gap-2"><div className="h-1.5 flex-1 overflow-hidden rounded-full bg-muted"><div className="h-full rounded-full bg-muted-foreground/60" style={{ width: `${row.original.weight * 100}%` }} /></div><span className="w-11 text-right">{fmt.pct(row.original.weight)}</span></div>
    ) },
    { accessorKey: 'profitLoss', header: 'P&L', meta: { numeric: true }, cell: ({ row }) => <span className={signClass(row.original.profitLoss)}>{fmt.signedUsd(row.original.profitLoss)} <span className="text-xs">({fmt.signedPct(row.original.profitLossPercent)})</span></span> },
    { id: 'insiders', header: 'Insiders 90d', meta: { numeric: true }, accessorFn: (r) => r.signal?.insiderNetShares90d ?? null, cell: ({ row }) => {
      const v = row.original.signal?.insiderNetShares90d
      return v === null || v === undefined ? <span className="text-muted-foreground">—</span> : <span className={signClass(v)}>{v > 0 ? '+' : ''}{fmt.compact(v)}</span>
    } },
    { id: 'analysts', header: 'Analysts', enableSorting: false, cell: ({ row }) => (row.original.signal?.latestRating ? <RatingBar r={row.original.signal.latestRating} width={96} /> : <span className="text-muted-foreground">—</span>) },
    { id: 'earnings', header: 'Earnings', enableSorting: false, cell: ({ row }) => {
      const e = row.original.signal?.nextEarnings
      return e ? <span className="text-xs whitespace-nowrap">{fmt.date(e.date)}</span> : <span className="text-muted-foreground">—</span>
    } },
    { id: 'remove', header: () => <span className="sr-only">Remove</span>, enableSorting: false, cell: ({ row }) => <RemoveHoldingButton accountId={accountId} symbol={row.original.symbol} /> },
  ]

  const txColumns: ColumnDef<Schema<'TransactionResponse'>>[] = [
    { accessorKey: 'transactionDate', header: 'Date', cell: ({ row }) => fmt.date(row.original.transactionDate) },
    { accessorKey: 'transactionType', header: 'Side', cell: ({ row }) => <Badge variant="outline" className={row.original.transactionType === 'BUY' ? 'border-positive/40 text-positive' : 'border-negative/40 text-negative'}>{row.original.transactionType === 'BUY' ? 'Buy' : 'Sell'}</Badge> },
    { accessorKey: 'symbol', header: 'Symbol' },
    { accessorKey: 'quantity', header: 'Qty', meta: { numeric: true } },
    { accessorKey: 'unitPrice', header: 'Price', meta: { numeric: true }, cell: ({ row }) => fmt.usd(row.original.unitPrice) },
    { accessorKey: 'totalAmount', header: 'Total', meta: { numeric: true }, cell: ({ row }) => fmt.usd(row.original.totalAmount) },
  ]

  return (
    <div className="space-y-6">
      <DataNotices notices={portfolio.data?.dataNotices} />
      {/* Bento: value chart leads; the money summary sits beside it. */}
      <div className="grid grid-cols-1 gap-4 md:grid-cols-6 lg:grid-cols-12">
        <ChartCard info="valueHistory" title="Account value" description="Total value against money put in, last 12 months" className="md:col-span-6 lg:col-span-8 lg:row-span-2" loading={history.isPending} error={history.isError}>
          <TimeSeriesChart data={history.data?.points ?? []} series={[{ key: 'totalValue', label: 'Value' }, { key: 'netInvested', label: 'Net invested', color: 'var(--muted-foreground)' }]} yFormat={fmt.usdCompact} />
        </ChartCard>
        <KpiCard className="md:col-span-3 lg:col-span-4" info="profitLoss" label="Profit and loss" value={<span className={signClass(pnl.data?.totalProfitLoss)}>{fmt.signedUsd(pnl.data?.totalProfitLoss)}</span>} hint={`${holdings.length} holdings · since purchase`} />
        <ChartCard className="md:col-span-3 lg:col-span-4" title="Cash and holdings" loading={portfolio.isPending} error={portfolio.isError}>
          <Donut height={200} data={[{ name: 'Holdings', value: total }, { name: 'Cash', value: portfolio.data?.cashBalance ?? 0 }]} center={fmt.usdCompact(portfolio.data?.totalAccountValue)} centerLabel="total" />
        </ChartCard>
      </div>
      <ChartCard title="Holdings" description={<span className="inline-flex items-center gap-1">With insider activity, analyst ratings and the next earnings date <InfoTip term="signals" /></span>} loading={portfolio.isPending} error={portfolio.isError}
        action={<AddHoldingDialog accountId={accountId} />}>
        {holdings.length ? <DataTable columns={columns} data={rows} searchable /> : (
          <div className="flex flex-col items-center gap-3 py-10 text-center">
            <p className="text-sm text-muted-foreground">No holdings yet. Add what you own, or import your trades from a CSV.</p>
            <CsvImport accountId={accountId} />
          </div>
        )}
      </ChartCard>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
        <ChartCard className="lg:col-span-5" info="profitLoss" title="Profit and loss by holding" loading={pnl.isPending} error={pnl.isError}>
          <BarList signed data={(pnl.data?.holdings ?? []).map((h) => ({ label: h.symbol, value: h.profitLoss, hint: fmt.signedPct(h.profitLossPercent) }))} format={fmt.signedUsd} />
        </ChartCard>
        <ChartCard className="lg:col-span-7" title="Transactions" loading={tx.isPending} error={tx.isError}>
          <DataTable columns={txColumns} data={tx.data?.content ?? []} searchable paging={tx.data && { page: tx.data.page, totalPages: tx.data.totalPages, totalElements: tx.data.totalElements, onPage: setPage }} />
        </ChartCard>
      </div>
    </div>
  )
}
