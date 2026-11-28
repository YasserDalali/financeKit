import { Info } from 'lucide-react'
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover'
import { GLOSSARY, type GlossaryKey } from '@/lib/glossary'
import { cn } from '@/lib/utils'

/** The (i) button: a plain-language explanation that opens on tap, click or keyboard (not hover only). 44px hit area. */
export function InfoTip({ term, className }: { term: GlossaryKey; className?: string }) {
  const g = GLOSSARY[term]
  return (
    <Popover>
      <PopoverTrigger asChild>
        <button type="button" aria-label={`About ${g.title.toLowerCase()}`}
          className={cn('relative inline-grid size-5 shrink-0 place-items-center rounded-full align-middle text-muted-foreground transition-colors hover:text-primary focus-visible:text-primary before:absolute before:-inset-3 before:content-[""]', className)}>
          <Info className="size-3.5" aria-hidden />
        </button>
      </PopoverTrigger>
      <PopoverContent side="top" align="start" className="w-72 text-sm leading-relaxed">
        <p className="mb-1 font-medium text-foreground">{g.title}</p>
        <p className="text-muted-foreground">{g.body}</p>
      </PopoverContent>
    </Popover>
  )
}
