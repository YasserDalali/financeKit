import type { ReactNode } from 'react'
import { fmt } from './format'

export function Timeline({ items }: { items: { date: string; title: ReactNode; detail?: ReactNode; href?: string | null }[] }) {
  return (
    <ol className="relative space-y-4 border-l pl-5">
      {items.map((i, k) => (
        <li key={k} className="relative">
          <span className="absolute top-1.5 -left-[23.5px] size-2 bg-primary" />
          <p className="text-xs text-muted-foreground">{fmt.date(i.date)}</p>
          <p className="text-sm font-medium">{i.href ? <a href={i.href} target="_blank" rel="noreferrer" className="hover:text-primary hover:underline">{i.title}</a> : i.title}</p>
          {i.detail && <p className="text-xs text-muted-foreground">{i.detail}</p>}
        </li>
      ))}
    </ol>
  )
}
