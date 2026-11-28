import { useState } from 'react'
import type { ColumnDef } from '@tanstack/react-table'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt } from '@/components/charts/format'
import { StackedBars } from '@/components/charts/StackedBars'
import { TimeSeriesChart } from '@/components/charts/TimeSeriesChart'
import { DataNotices } from '@/components/DataNotices'
import { DataTable } from '@/components/DataTable'
import { StatGrid } from '@/components/StatGrid'
import { Segmented } from '@/components/Segmented'
import { useSymbol } from '@/features/accounts/useAccountId'

type Period = Schema<'PeriodType'>
const LINES: [Schema<'LineItem'>, string][] = [
  ['REVENUE', 'Revenue'], ['GROSS_PROFIT', 'Gross profit'], ['OPERATING_INCOME', 'Operating income'], ['NET_INCOME', 'Net income'],
  ['OPERATING_CASH_FLOW', 'Operating cash flow'], ['CAPEX', 'Capital expenditure'], ['TOTAL_ASSETS', 'Total assets'], ['TOTAL_LIABILITIES', 'Total liabilities'],
  ['EQUITY', 'Equity'], ['CASH', 'Cash'], ['TOTAL_DEBT', 'Total debt'], ['EPS_DILUTED', 'EPS (diluted)'],
]

export default function FundamentalsPage() {
  const symbol = useSymbol()
  const [period, setPeriod] = useState<Period>('ANNUAL')
  const st = $api.useQuery('get', '/api/v1/fundamentals/{symbol}/statements', { params: { path: { symbol }, query: { period, years: 5 } } })
  const ratios = $api.useQuery('get', '/api/v1/fundamentals/{symbol}/ratios', { params: { path: { symbol } } })
  const pe = $api.useQuery('get', '/api/v1/market/{symbol}/pe-history', { params: { path: { symbol } } })
  const list = st.data?.statements ?? []
  const item = (s: (typeof list)[number], k: string) => (s.items as Record<string, number | undefined>)[k]
  const periodLabel = (d: string) => (period === 'ANNUAL' ? d.slice(0, 4) : fmt.month(d))

  const bars = list.map((s) => ({ period: periodLabel(s.periodEnd), revenue: item(s, 'REVENUE') ?? null, netIncome: item(s, 'NET_INCOME') ?? null }))
  const margins = list.map((s) => {
    const rev = item(s, 'REVENUE')
    const m = (k: string) => (rev && item(s, k) !== undefined ? item(s, k)! / rev : null)
    return { date: s.periodEnd, gross: m('GROSS_PROFIT'), operating: m('OPERATING_INCOME'), net: m('NET_INCOME') }
  })

  type Row = { line: string; values: (number | undefined)[] }
  const rows: Row[] = LINES.map(([k, label]) => ({ line: label, values: list.map((s) => item(s, k)) }))
  const columns: ColumnDef<Row>[] = [
    { accessorKey: 'line', header: 'Line item', enableSorting: false },
    ...list.map((s, i): ColumnDef<Row> => ({ id: s.periodEnd, header: periodLabel(s.periodEnd), meta: { numeric: true }, enableSorting: false,
      cell: ({ row }) => (row.original.line.startsWith('EPS') ? fmt.num(row.original.values[i]) : fmt.usdCompact(row.original.values[i])) })),
  ]
  const r = ratios.data

  return (
    <div className="space-y-4">
      <Segmented value={period} options={[{ value: 'ANNUAL', label: 'Annual' }, { value: 'QUARTER', label: 'Quarterly' }] as const} onChange={setPeriod} />
      <DataNotices notices={r?.dataNotices} />
      <ChartCard info="ratios" title="Ratios" description={r ? `As of ${fmt.date(r.asOf)}` : undefined} freshness={r?.freshness} loading={ratios.isPending} error={ratios.isError}>
        <StatGrid items={[
          { label: 'Gross margin', value: fmt.pct(r?.grossMargin) }, { label: 'Operating margin', value: fmt.pct(r?.operatingMargin) },
          { label: 'Net margin', value: fmt.pct(r?.netMargin) }, { label: 'FCF margin', value: fmt.pct(r?.fcfMargin) },
          { label: 'ROE', value: fmt.pct(r?.roe) }, { label: 'ROA', value: fmt.pct(r?.roa) },
          { label: 'Current ratio', value: fmt.num(r?.currentRatio) }, { label: 'Debt to equity', value: fmt.num(r?.debtToEquity) },
          { label: 'Interest coverage', value: fmt.num(r?.interestCoverage, 1) }, { label: 'P/E (TTM)', value: fmt.num(r?.peTtm, 1) },
          { label: 'P/S (TTM)', value: fmt.num(r?.psTtm, 1) }, { label: 'EV/EBITDA', value: fmt.num(r?.evToEbitda, 1) },
        ]} />
      </ChartCard>
      <div className="grid gap-4 lg:grid-cols-2">
        <ChartCard title="Revenue and net income" freshness={st.data?.freshness} loading={st.isPending} error={st.isError}>
          <StackedBars data={bars} x="period" stacked={false} series={[{ key: 'revenue', label: 'Revenue' }, { key: 'netIncome', label: 'Net income' }]} yFormat={fmt.usdCompact} />
        </ChartCard>
        <ChartCard title="Margins" loading={st.isPending} error={st.isError}>
          <TimeSeriesChart data={margins} kind="line" series={[{ key: 'gross', label: 'Gross' }, { key: 'operating', label: 'Operating' }, { key: 'net', label: 'Net' }]} yFormat={(v) => fmt.pct(v, 0)} />
        </ChartCard>
      </div>
      <ChartCard info="pe" title="Trailing P/E" description="Month-end price over trailing-twelve-month diluted EPS, as filed" freshness={pe.data?.freshness} loading={pe.isPending} error={pe.isError}>
        <TimeSeriesChart data={pe.data?.points ?? []} series={[{ key: 'pe', label: 'P/E' }]} kind="line" yFormat={(v) => `${v.toFixed(0)}×`} />
      </ChartCard>
      <ChartCard title="Statements" loading={st.isPending} error={st.isError}>
        <DataTable columns={columns} data={rows} />
      </ChartCard>
    </div>
  )
}
