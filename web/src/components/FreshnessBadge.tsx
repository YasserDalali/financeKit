import { Badge } from '@/components/ui/badge'
import { Tooltip, TooltipContent, TooltipTrigger } from '@/components/ui/tooltip'
import type { Schema } from '@/api/types'

const SOURCES: Record<string, string> = { tiingo: 'Tiingo', sec: 'SEC', finnhub: 'Finnhub', fmp: 'FMP', fred: 'FRED', bls: 'BLS', comtrade: 'UN Comtrade', french: 'Ken French', worldbank: 'World Bank', imf: 'IMF', oecd: 'OECD', yahoo: 'Yahoo', alpaca: 'Alpaca', bea: 'BEA', treasury: 'US Treasury', nyfed: 'NY Fed' }
/** Display name of a data source id ("sec" → "SEC"). */
export const sourceName = (id: string) => SOURCES[id.toLowerCase()] ?? id.charAt(0).toUpperCase() + id.slice(1)

const when = (iso: string) => new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })

/** Shows where market data came from and flags cached (stale) answers. */
export function FreshnessBadge({ freshness }: { freshness?: Schema<'Freshness'> | null }) {
  if (!freshness) return null
  return (
    <Tooltip>
      <TooltipTrigger asChild>
        <Badge variant="outline" className={freshness.stale ? 'border-amber-500 text-amber-700' : 'text-muted-foreground'}>
          {freshness.stale ? 'Last saved copy' : `Source: ${sourceName(freshness.source)}`}
        </Badge>
      </TooltipTrigger>
      <TooltipContent>
        {freshness.stale ? 'Live data could not be loaded. ' : ''}
        From {sourceName(freshness.source)}, {when(freshness.fetchedAt)}
      </TooltipContent>
    </Tooltip>
  )
}
