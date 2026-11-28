import type { ColumnDef } from '@tanstack/react-table'
import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt } from '@/components/charts/format'
import { Meter } from '@/components/charts/Meter'
import { DataTable } from '@/components/DataTable'
import { sourceName } from '@/components/FreshnessBadge'
import { PageHeader } from '@/components/PageHeader'
import { StatGrid } from '@/components/StatGrid'
import { Badge } from '@/components/ui/badge'
import { DataFlowGraph, resourceName, StorageSankey } from './DataFlow'

const ago = (iso?: string | null) => {
  if (!iso) return 'never'
  const h = (Date.now() - new Date(iso).getTime()) / 36e5
  return h < 1 ? 'less than an hour ago' : h < 48 ? `${Math.round(h)} h ago` : fmt.date(iso)
}

/** Where every number in the app comes from: sources, what is stored, what is stale, and each source's budget. Open to every signed-in user. */
export default function DataStatusPage() {
  const s = $api.useQuery('get', '/api/v1/data/status')
  // Until the API opens this endpoint to everyone (requested), a non-admin gets 403: say so instead of a generic error.
  const forbidden = s.error?.code === 'FORBIDDEN'
  const resources = s.data?.resources ?? []
  const stored = resources.reduce((t, r) => t + r.storedKeys, 0)
  const stale = resources.reduce((t, r) => t + r.staleKeys, 0)
  const sources = new Set(resources.flatMap((r) => r.layers))

  const columns: ColumnDef<Schema<'ResourceStatus'>>[] = [
    { accessorKey: 'resource', header: 'Data', cell: ({ row }) => <span className="font-medium">{resourceName(row.original.resource)}</span> },
    { id: 'layers', header: 'Sources, in the order we try them', enableSorting: false, cell: ({ row }) => (
      <div className="flex flex-wrap items-center gap-1">{row.original.layers.map((l, i) => (
        <span key={l} className="inline-flex items-center gap-1">{i > 0 && <span className="text-muted-foreground">→</span>}<Badge variant={i === 0 ? 'secondary' : 'outline'}>{sourceName(l)}</Badge></span>
      ))}</div>
    ) },
    { accessorKey: 'storedKeys', header: 'Stored', meta: { numeric: true } },
    { accessorKey: 'staleKeys', header: 'Stale', meta: { numeric: true }, cell: ({ row }) => <span className={row.original.staleKeys ? 'text-warning' : ''}>{row.original.staleKeys}</span> },
    { accessorKey: 'lastSuccess', header: 'Last refresh', cell: ({ row }) => ago(row.original.lastSuccess) },
  ]

  if (forbidden) return (
    <div className="space-y-6">
      <PageHeader title="Data status" description="Where every number in FinRisk comes from." />
      <p className="text-sm text-muted-foreground">Data status is not open to your account yet. The server still limits it to admins; opening it to everyone has been requested.</p>
    </div>
  )

  return (
    <div className="space-y-6">
      <PageHeader title="Data status" description="Where every number in FinRisk comes from: the sources we ask, what we keep, what is out of date, and how much of each free quota is used." />
      <StatGrid items={[
        { label: 'Kinds of data', value: s.data ? resources.length : '…' },
        { label: 'Items stored', value: s.data ? fmt.compact(stored) : '…' },
        { label: 'Out of date', value: s.data ? `${stale} (${fmt.pct(stored ? stale / stored : 0, 0)})` : '…', className: stale ? 'text-warning' : '' },
        { label: 'Sources', value: s.data ? sources.size : '…' },
      ]} />

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
        <ChartCard className="lg:col-span-5" title="What we keep" description="Width = stored items. Out-of-date items are still shown in the app, marked “last saved copy”." loading={s.isPending} error={s.isError}>
          <StorageSankey resources={resources} />
        </ChartCard>
        <ChartCard className="lg:col-span-7" title="How data flows" description="Solid line = first source we ask; dashed = fallbacks, in order. Right: the pages that use it." loading={s.isPending} error={s.isError}>
          <DataFlowGraph resources={resources} />
        </ChartCard>
      </div>

      <ChartCard title="Cache by kind of data" loading={s.isPending} error={s.isError}>
        <DataTable columns={columns} data={resources} searchable />
      </ChartCard>

      <ChartCard title="Free quota used" description="Each source limits how often we may ask. Limits we have not hit are not shown." loading={s.isPending} error={s.isError}>
        <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {(s.data?.budgets ?? []).map((b) => (
            <div key={b.source} className="space-y-2">
              <p className="text-sm font-medium">{sourceName(b.source)}</p>
              {b.perDay > 0 && <Meter label="Today" value={b.usedToday} max={b.perDay} display={`${b.usedToday} / ${b.perDay}`} />}
              {b.perMonth > 0 && <Meter label="This month" value={b.usedThisMonth} max={b.perMonth} display={`${b.usedThisMonth} / ${b.perMonth}`} />}
              {!b.perDay && !b.perMonth && <p className="text-sm text-muted-foreground">{b.perMinute ? `Up to ${b.perMinute} a minute · ` : ''}{b.usedToday} calls today</p>}
            </div>
          ))}
        </div>
      </ChartCard>
    </div>
  )
}
