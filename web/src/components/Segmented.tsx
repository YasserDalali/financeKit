import { cn } from '@/lib/utils'

type Props<T extends string> = { value: T; options: readonly T[] | readonly { value: T; label: string }[]; onChange: (v: T) => void; size?: 'sm' | 'default'; className?: string }

/** Equal-width option buttons (ranges, periods, filters). Every segment gets the same width. */
export function Segmented<T extends string>({ value, options, onChange, size = 'sm', className }: Props<T>) {
  const items = options.map((o) => (typeof o === 'string' ? { value: o, label: o } : o))
  return (
    <div role="radiogroup" className={cn('inline-grid auto-cols-fr grid-flow-col gap-0.5 rounded-md border bg-muted p-0.5', className)}>
      {items.map((o) => (
        <button key={o.value} type="button" role="radio" aria-checked={o.value === value} onClick={() => onChange(o.value)}
          className={cn('min-w-12 rounded-[calc(var(--radius)-2px)] px-3 text-[13px] font-medium whitespace-nowrap transition-[background-color,color,box-shadow] duration-300 ease-[var(--ease-expo)]', size === 'sm' ? 'h-7' : 'h-8',
            o.value === value ? 'bg-card text-foreground shadow-[0_1px_2px_rgba(10,11,31,0.1)]' : 'text-muted-foreground hover:text-foreground')}>
          {o.label}
        </button>
      ))}
    </div>
  )
}
