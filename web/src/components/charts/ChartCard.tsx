import type { ReactNode } from 'react'
import { FreshnessBadge } from '@/components/FreshnessBadge'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { InfoTip } from '@/components/InfoTip'
import type { GlossaryKey } from '@/lib/glossary'
import type { Schema } from '@/api/types'

type Props = {
  title: string
  description?: ReactNode
  freshness?: Schema<'Freshness'> | null
  action?: ReactNode
  loading?: boolean
  /** the request failed (for example 503 DATA_UNAVAILABLE): show a calm notice instead of an empty chart */
  error?: boolean
  empty?: boolean
  className?: string
  /** glossary entry behind an (i) button next to the title */
  info?: GlossaryKey
  children: ReactNode
}

/** Card frame for one chart: title, source badge, loading and empty states. */
export function ChartCard({ title, description, freshness, action, loading, error, empty, className, info, children }: Props) {
  return (
    <Card className={className}>
      <CardHeader>
        <CardTitle className="flex items-center gap-1.5 text-[15px] font-medium tracking-[-0.01em]">{title}{info && <InfoTip term={info} />}</CardTitle>
        {description && <CardDescription className="text-[13px] leading-snug">{description}</CardDescription>}
        {(freshness || action) && (
          <CardAction className="flex items-center gap-2">
            {action}
            <FreshnessBadge freshness={freshness} />
          </CardAction>
        )}
      </CardHeader>
      {/* flex-1 + flex-col: in a bento row the body takes the row's height, and charts/stat tiles grow into it instead of leaving white space. */}
      <CardContent className="flex flex-1 flex-col">
        {loading && !error ? <Skeleton className="h-56 w-full rounded-md" /> : error ? (
          <div className="grid min-h-32 place-items-center rounded-md border border-dashed bg-muted/40 px-4 py-8 text-center text-sm text-muted-foreground">
            <p><span className="font-medium text-foreground">Data unavailable right now.</span><br />No source answered and nothing is stored yet. It will fill in once a source responds.</p>
          </div>
        ) : empty ? <p className="py-10 text-center text-sm text-muted-foreground">No data.</p> : children}
      </CardContent>
    </Card>
  )
}
