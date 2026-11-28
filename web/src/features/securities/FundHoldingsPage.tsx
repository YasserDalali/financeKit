import { $api } from '@/api/query'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt } from '@/components/charts/format'
import { Gauge } from '@/components/charts/Gauge'
import { Treemap } from '@/components/charts/Treemap'
import { useSymbol } from '@/features/accounts/useAccountId'

export default function FundHoldingsPage() {
  const symbol = useSymbol()
  const h = $api.useQuery('get', '/api/v1/market/funds/{symbol}/holdings', { params: { path: { symbol } } })
  return (
    <div className="grid gap-4 lg:grid-cols-3">
      <ChartCard title="Holdings" description={h.data ? `As of ${fmt.date(h.data.asOf)}` : undefined} className="lg:col-span-2" freshness={h.data?.freshness} loading={h.isPending} error={h.isError} empty={!h.data?.holdings.length}>
        <Treemap data={(h.data?.holdings ?? []).map((x) => ({ name: x.symbol, value: x.weight, hint: x.name ?? undefined }))} height={360} />
      </ChartCard>
      <ChartCard title="Coverage" description="Share of the fund we could identify" loading={h.isPending} error={h.isError}>
        <Gauge good="high" value={h.data ? Math.round(h.data.coverage * 100) : null} label="Identified holdings" caption="% identified" />
        <p className="mt-4 text-sm text-muted-foreground">Funds report holdings quarterly with about a 60-day lag. Bonds, cash and derivatives without a ticker are left out.</p>
      </ChartCard>
    </div>
  )
}
