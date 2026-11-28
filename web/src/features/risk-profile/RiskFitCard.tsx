import { $api } from '@/api/query'
import type { Schema } from '@/api/types'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt } from '@/components/charts/format'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { BAND_LABEL } from './labels'

const STATUS: Record<Schema<'RiskFitRow'>['status'], { label: string; className: string }> = {
  WITHIN: { label: 'Within', className: 'border-positive/40 text-positive' },
  NEAR: { label: 'Near', className: 'border-warning/50 text-amber-700' },
  ABOVE: { label: 'Above', className: 'border-negative/40 bg-negative/5 text-negative' },
  UNKNOWN: { label: '—', className: 'text-muted-foreground' },
}
const value = (r: Schema<'RiskFitRow'>, v: number | null | undefined) => (r.metric === 'AVG_CORRELATION' ? fmt.num(v) : fmt.pct(v, 1))

/** "Fit with your tolerance": each account metric against the limit implied by the account's risk profile. */
export function RiskFitCard({ accountId, onStart }: { accountId: number; onStart: () => void }) {
  const fit = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk-fit', { params: { path: { accountId } } }, { retry: false })
  // 404 = no profile yet (offer the wizard); any other error is a data problem, shown by ChartCard.
  if (fit.error?.code === 'NOT_FOUND') {
    return (
      <ChartCard info="riskFit" title="Fit with your tolerance" className="lg:col-span-3">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <p className="max-w-xl text-sm text-muted-foreground">Answer 15 short questions (about 4 minutes) and we will compare this account's volatility, drawdowns and concentration with what you can afford and stomach.</p>
          <Button onClick={onStart}>Set risk tolerance</Button>
        </div>
      </ChartCard>
    )
  }
  const f = fit.data
  return (
    <ChartCard info="riskFit" title="Fit with your tolerance" className="lg:col-span-3" loading={fit.isPending} error={fit.isError}
      description={f ? `${BAND_LABEL[f.band]} tolerance (${f.toleranceScore}/100), limited by ${f.limitedBy === 'CAPACITY' ? 'what the account can afford' : 'what you can stomach'}` : undefined}
      action={<Button variant="outline" size="sm" onClick={onStart}>Retake</Button>}>
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead><tr className="text-left"><th className="eyebrow pb-2 font-medium">Metric</th><th className="eyebrow pb-2 text-right font-medium">This account</th><th className="eyebrow pb-2 text-right font-medium">Your limit</th><th className="eyebrow pb-2 pl-6 font-medium">Fit</th></tr></thead>
          <tbody className="divide-y">
            {(f?.rows ?? []).map((r) => (
              <tr key={r.metric}>
                <td className="py-2.5 pr-4">{r.label}{r.note && <p className="text-xs text-muted-foreground">{r.note}</p>}</td>
                <td className="py-2.5 text-right tabular-nums">{value(r, r.value)}</td>
                <td className="py-2.5 text-right tabular-nums text-muted-foreground">{value(r, r.limit)}</td>
                <td className="py-2.5 pl-6"><Badge variant="outline" className={cn('min-w-16 justify-center', STATUS[r.status].className)}>{STATUS[r.status].label}</Badge></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="mt-3 text-xs text-muted-foreground">Near = within 10 % of the limit. A dash means an input is stale or missing; the row says which.</p>
    </ChartCard>
  )
}
