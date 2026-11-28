import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'
import { InfoTip } from '@/components/InfoTip'
import type { GlossaryKey } from '@/lib/glossary'

/** Row of small stat tiles separated by hairlines. */
export function StatGrid({ items, className }: { items: { label: string; value: ReactNode; className?: string; info?: GlossaryKey }[]; className?: string }) {
  return (
    <dl className={cn('grid flex-1 auto-rows-fr grid-cols-2 gap-px overflow-hidden rounded-lg border bg-border sm:grid-cols-4', className)}>
      {items.map((i) => (
        <div key={i.label} className="flex flex-col justify-center bg-card px-4 py-3.5">
          <dt className="eyebrow flex items-center gap-1">{i.label}{i.info && <InfoTip term={i.info} />}</dt>
          <dd className={cn('mt-1.5 text-xl leading-tight font-medium tracking-[-0.02em] tabular-nums', i.className)}>{i.value}</dd>
        </div>
      ))}
    </dl>
  )
}
