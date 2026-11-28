import { useState } from 'react'
import { $api } from '@/api/query'
import { cn } from '@/lib/utils'

type Props = {
  symbol: string
  /** company name, used as alt text; falls back to the symbol */
  name?: string | null
  /** logo URL when the caller already has the profile. Omit to read it from the profile cache (never fetches). */
  url?: string | null
  size?: number
  className?: string
}

/** Cached profile logo for a symbol, if some page already loaded it. enabled:false means this never causes a request. */
export function useCachedLogo(symbol: string) {
  const q = $api.useQuery('get', '/api/v1/market/{symbol}/profile', { params: { path: { symbol: symbol.toUpperCase() } } }, { enabled: false })
  return { url: q.data?.logoUrl ?? null, name: q.data?.name ?? null }
}

/** Company logo (the FinRisk brand mark is LogoMark in Logo.tsx): lazy image, fixed square, small radius. A missing or dead URL falls back to a letter badge, never a broken image. */
export function CompanyLogo({ symbol, name, url, size = 24, className }: Props) {
  const cached = useCachedLogo(symbol)
  const src = url === undefined ? cached.url : url
  const label = name ?? cached.name ?? symbol
  const [failed, setFailed] = useState<string | null>(null)
  const box = { width: size, height: size }
  if (!src || failed === src) {
    return (
      <span aria-hidden className={cn('inline-grid shrink-0 place-items-center rounded-sm bg-muted font-medium text-muted-foreground uppercase', className)} style={{ ...box, fontSize: Math.max(10, size * 0.42) }}>
        {symbol.replace(/[^A-Za-z0-9]/g, '').charAt(0)}
      </span>
    )
  }
  return <img src={src} alt={`${label} logo`} loading="lazy" decoding="async" referrerPolicy="no-referrer" onError={() => setFailed(src)}
    className={cn('shrink-0 rounded-sm bg-white object-contain ring-1 ring-border', className)} style={box} />
}
