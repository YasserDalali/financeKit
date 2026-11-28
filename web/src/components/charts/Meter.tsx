import { Progress } from '@/components/ui/progress'

/** Share of a limit: fund coverage, HHI, data budgets. */
export function Meter({ label, value, max = 1, display }: { label: string; value: number; max?: number; display?: string }) {
  const pct = max > 0 ? Math.min(100, (value / max) * 100) : 0
  return (
    <div className="space-y-1.5">
      <div className="flex justify-between text-sm">
        <span className="text-muted-foreground">{label}</span>
        <span className="tabular-nums">{display ?? `${Math.round(pct)} %`}</span>
      </div>
      <Progress value={pct} className={pct > 90 ? '[&>div]:bg-negative' : undefined} />
    </div>
  )
}
