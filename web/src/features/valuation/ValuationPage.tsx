import { useMemo, useState } from 'react'
import { $api } from '@/api/query'
import { BarList } from '@/components/charts/BarList'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt, signClass } from '@/components/charts/format'
import { QuartileBand } from '@/components/charts/QuartileBand'
import { StackedBars } from '@/components/charts/StackedBars'
import { Link, Navigate } from 'react-router'
import { useSymbol } from '@/features/accounts/useAccountId'
import { useActiveAccount } from '@/app/account'
import { useDebounced } from '@/lib/debounce'
import { StatGrid } from '@/components/StatGrid'
import { Badge } from '@/components/ui/badge'
import { Field, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'

type Inputs = { discountRate: number; terminalGrowthRate: number; growthRate: number; metric: 'PE' | 'PB' | 'PS' | 'EV_EBITDA' }
const num = (s: string) => (s === '' ? 0 : Number(s))
const keep = { placeholderData: <T,>(prev: T) => prev }

function useHeldStocks() {
  const { account, isError, isPending } = useActiveAccount()
  const accountId = account?.id ?? 0
  const portfolio = $api.useQuery('get', '/api/v1/accounts/{accountId}/portfolio', { params: { path: { accountId } } }, { enabled: accountId > 0 })
  return { held: (portfolio.data?.holdings ?? []).filter((h) => h.assetType === 'STOCK').map((h) => h.symbol), ready: portfolio.isSuccess || isError || (!isPending && accountId === 0) }
}

/** /valuation: open the Valuation tab of the first stock in the selected account. */
export function ValuationRedirect() {
  const { held, ready } = useHeldStocks()
  if (!ready) return null
  return <Navigate to={`/securities/${held[0] ?? 'AAPL'}/valuation`} replace />
}

/** Valuation tab of a stock: DCF, DDM, Lynch and peers; every input change recomputes at once. */
export default function ValuationPage() {
  const ticker = useSymbol()
  const { held } = useHeldStocks()
  const [v, setV] = useState<Inputs>({ discountRate: 0.09, terminalGrowthRate: 0.025, growthRate: 0.08, metric: 'PE' })
  const inputs = useMemo(() => ({ ...v, ticker }), [v, ticker])
  const d = useDebounced(inputs, 300)
  const ready = d.ticker.length > 0 && d.discountRate > d.terminalGrowthRate
  const base = { ticker: d.ticker, discountRate: d.discountRate, terminalGrowthRate: d.terminalGrowthRate }
  const dcf = $api.useQuery('post', '/api/v1/valuation/dcf', { body: { ...base, growthRate: d.growthRate, projectionYears: 10 } }, { enabled: ready, ...keep })
  const ddm = $api.useQuery('post', '/api/v1/valuation/ddm', { body: base }, { enabled: ready, ...keep })
  const lynch = $api.useQuery('post', '/api/v1/valuation/lynch', { body: { ticker: d.ticker } }, { enabled: ready, ...keep })
  const peer = $api.useQuery('post', '/api/v1/valuation/analyze', { body: { ticker: d.ticker, metric: d.metric } }, { enabled: ready, ...keep })
  const compare = $api.useQuery('post', '/api/v1/valuation/compare', { body: { ...base, metric: d.metric, growthRate: d.growthRate, projectionYears: 10 } }, { enabled: ready, ...keep })

  const price = dcf.data?.price ?? lynch.data?.price ?? null
  const models = [
    { label: 'DCF', value: dcf.data?.result.intrinsicValue, upside: dcf.data?.result.upside },
    { label: 'Dividend (DDM)', value: ddm.data?.result.intrinsicValue, upside: ddm.data?.result.upside },
    { label: 'Peter Lynch', value: lynch.data?.result.fairValue, upside: lynch.data?.result.upside },
  ]
  const field = (k: Exclude<keyof Inputs, 'metric'>, label: string) => (
    <Field><FieldLabel htmlFor={k}>{label}</FieldLabel><Input id={k} type="number" step="0.005" value={String(v[k])} onChange={(e) => setV((s) => ({ ...s, [k]: num(e.target.value) }))} /></Field>
  )

  return (
    <div className="space-y-6">
      <ChartCard title="Assumptions" description="Results update as you type.">
        <div>
          <FieldGroup className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {field('discountRate', 'Discount rate')}
            {field('terminalGrowthRate', 'Terminal growth')}
            {field('growthRate', 'Growth (DCF)')}
            <Field>
              <FieldLabel>Peer metric</FieldLabel>
              <Select value={v.metric} onValueChange={(m) => setV((s) => ({ ...s, metric: m as Inputs['metric'] }))}>
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>{(['PE', 'PB', 'PS', 'EV_EBITDA'] as const).map((m) => <SelectItem key={m} value={m}>{m.replace('_', '/')}</SelectItem>)}</SelectContent>
              </Select>
            </Field>
          </FieldGroup>
          {held.length > 0 && <p className="mt-3 text-xs text-muted-foreground">Value another of your stocks: {held.filter((h) => h !== ticker).map((h) => <Link key={h} to={`/securities/${h}/valuation`} className="mr-2 inline-block py-1 underline-offset-4 hover:text-primary hover:underline">{h}</Link>)}</p>}
          {!ready && d.ticker && <p className="mt-2 text-sm text-negative">The discount rate must be above terminal growth.</p>}
        </div>
      </ChartCard>

      {ready && dcf.data && (
        <>
          <StatGrid items={[
            { label: 'Price', value: fmt.usd(price) },
            ...models.map((m) => ({ label: m.label, value: <>{fmt.usd(m.value)} <span className={`text-sm ${signClass(m.upside)}`}>{fmt.signedPct(m.upside)}</span></> })),
          ]} />
          <div className="grid gap-4 lg:grid-cols-3">
            <ChartCard info="dcf" title="Value vs price" description="Each model's value per share; the dashed line is today's price" className="lg:col-span-2">
              <BarList sort={false} data={models.map((m) => ({ label: m.label.split(' ')[0], value: m.value ?? null, hint: `upside ${fmt.signedPct(m.upside)}` }))} format={fmt.usd} refX={price ?? undefined} refLabel={`price ${fmt.usd(price)}`} above="better" />
            </ChartCard>
            <ChartCard title="Verdict" description="DCF and peers combined" loading={compare.isPending} error={compare.isError}>
              <p className="text-3xl font-medium">{compare.data?.verdict.replaceAll('_', ' ').toLowerCase() ?? '…'}</p>
              {peer.data && <Badge variant="outline" className="mt-3">{peer.data.signal.replace('_', ' ').toLowerCase()} on {peer.data.metric}</Badge>}
            </ChartCard>
            <ChartCard info="dcf" title="Where the DCF value comes from">
              <StackedBars data={[{ part: 'DCF', cashFlows: dcf.data.result.pvFcf, terminal: dcf.data.result.pvTerminal }]} x="part" series={[{ key: 'cashFlows', label: 'Forecast cash flows' }, { key: 'terminal', label: 'Terminal value' }]} yFormat={(x) => fmt.usd(x)} height={200} />
            </ChartCard>
            <ChartCard info="peers" title={`${peer.data?.metric.replace('_', '/') ?? ''} against ${peer.data?.sector.replaceAll('_', ' ').toLowerCase() ?? ''} peers`} description="Band = middle half of peers; line = median" className="lg:col-span-2" loading={peer.isPending} error={peer.isError}>
              {peer.data && <QuartileBand {...peer.data.quartiles} value={peer.data.value} />}
            </ChartCard>
          </div>
        </>
      )}
    </div>
  )
}
