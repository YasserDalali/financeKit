import type { ReactNode } from 'react'
import { Card, CardContent } from '@/components/ui/card'
import { InfoTip } from '@/components/InfoTip'
import type { GlossaryKey } from '@/lib/glossary'

export function KpiCard({ label, value, hint, info, className }: { label: string; value: ReactNode; hint?: ReactNode; info?: GlossaryKey; className?: string }) {
  return (
    <Card className={`gap-0 ${className ?? ''}`}>
      <CardContent className="space-y-2">
        <p className="eyebrow flex items-center gap-1">{label}{info && <InfoTip term={info} />}</p>
        <p className="text-[2rem] leading-none font-medium tracking-[-0.03em] tabular-nums">{value ?? '—'}</p>
        {hint && <p className="text-[13px] text-muted-foreground">{hint}</p>}
      </CardContent>
    </Card>
  )
}
