import { useEffect, type ReactNode } from 'react'
import { cn } from '@/lib/utils'

type Props = { title: string; description?: string; actions?: ReactNode; eyebrow?: string; /** small node shown before the title, e.g. a company logo */ leading?: ReactNode; /** the rare serif display title (Overview greeting) */ serif?: boolean; /** browser-tab name when the visible title is not one (e.g. a greeting) */ docTitle?: string; /** centre the title block (search-first pages) */ center?: boolean }

export function PageHeader({ title, description, actions, eyebrow, serif, leading, docTitle, center }: Props) {
  // The browser tab and history name the page, e.g. "Risk · Long-term growth · FinRisk".
  useEffect(() => { document.title = [docTitle ?? title, eyebrow && !serif ? eyebrow : null, 'FinRisk'].filter(Boolean).join(' · ') }, [docTitle, title, eyebrow, serif])
  return (
    <header className={cn('flex flex-wrap items-end gap-x-6 gap-y-4 pt-2 pb-1', center ? 'justify-center text-center' : 'justify-between')}>
      <div className="min-w-0">
        {eyebrow && <p className="eyebrow mb-2">{eyebrow}</p>}
        <h1 className={cn('flex items-center gap-3 text-foreground', center && 'justify-center', serif ? 'font-serif text-[clamp(2.5rem,4.5vw,3.5rem)] leading-[1.02] font-normal tracking-[-0.02em]' : 'text-[1.75rem] leading-tight font-medium tracking-[-0.025em]')}>{leading}{title}</h1>
        {description && <p className={cn('mt-2 max-w-2xl text-[15px] leading-relaxed text-muted-foreground', center && 'mx-auto')}>{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 items-center gap-2">{actions}</div>}
    </header>
  )
}
