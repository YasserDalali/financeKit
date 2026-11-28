import { useState } from 'react'
import { useQueries } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { ArrowRight } from 'lucide-react'
import { $api } from '@/api/query'
import { CompanyLogo } from '@/components/CompanyLogo'
import { PageHeader } from '@/components/PageHeader'
import { Badge } from '@/components/ui/badge'
import { Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList } from '@/components/ui/command'
import { useDebounced } from '@/lib/debounce'

const SUGGEST = {
  Stocks: [['AAPL', 'Apple'], ['MSFT', 'Microsoft'], ['NVDA', 'NVIDIA'], ['AMZN', 'Amazon'], ['GOOGL', 'Alphabet'], ['META', 'Meta Platforms'], ['JPM', 'JPMorgan Chase'], ['XOM', 'Exxon Mobil']],
  Funds: [['SPY', 'S&P 500'], ['QQQ', 'Nasdaq-100'], ['VTI', 'Total US market'], ['SCHD', 'US dividend'], ['VNQ', 'Real estate'], ['GLD', 'Gold']],
} as const

/** Search every US-listed stock and ETF; popular picks show until you type. */
export default function SecuritiesPage() {
  const [q, setQ] = useState('')
  const navigate = useNavigate()
  const term = useDebounced(q.trim(), 200)
  const search = $api.useQuery('get', '/api/v1/securities/search', { params: { query: { q: term, limit: 10 } } }, { enabled: term.length > 0, placeholderData: (p) => p })
  const go = (s: string) => s.trim() && navigate(`/securities/${s.trim().toUpperCase()}`)
  const typed = q.trim().toUpperCase()
  const results = term ? search.data?.results ?? [] : []

  // Search results carry logoUrl. The fixed popular picks don't, so preload their profiles once (cached for a day); CompanyLogo reads them from the cache.
  const picks = Object.values(SUGGEST).flat().map(([s]) => s)
  useQueries({ queries: picks.map((symbol) => ({ ...$api.queryOptions('get', '/api/v1/market/{symbol}/profile', { params: { path: { symbol } } }), staleTime: 864e5, retry: false })) })

  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-6 pt-[6vh] text-center">
      <PageHeader center title="Securities" description="Search any US-listed stock or fund. Ones we don't track yet are fetched the first time you open them." />
      <Command className="border text-left shadow-sm" shouldFilter={false}>
        <CommandInput value={q} onValueChange={setQ} placeholder="Ticker or company name, e.g. NVID" className="h-12 text-base" aria-label="Search securities" />
        <CommandList className="max-h-96">
          {typed ? (
            <>
              <CommandGroup heading={search.isFetching && !results.length ? 'Searching…' : 'Results'}>
                {results.map((r) => (
                  <CommandItem key={r.symbol} value={r.symbol} onSelect={() => go(r.symbol)} className="gap-3">
                    <CompanyLogo symbol={r.symbol} name={r.name} url={r.logoUrl} size={22} />
                    <span className="w-14 font-medium">{r.symbol}</span>
                    <span className="min-w-0 flex-1 truncate text-muted-foreground">{r.name}</span>
                    <span className="text-xs text-muted-foreground">{r.type === 'FUND' ? 'Fund' : 'Stock'}{r.exchange ? ` · ${r.exchange}` : ''}</span>
                    <Badge variant="outline" className={r.seeded ? 'border-positive/40 text-positive' : 'text-muted-foreground'}>{r.seeded ? 'Tracked' : 'On demand'}</Badge>
                  </CommandItem>
                ))}
              </CommandGroup>
              {search.isError && <p className="px-3 py-2 text-sm text-muted-foreground">Search is unavailable right now.</p>}
              {!search.isFetching && !search.isError && term && !results.length && <CommandEmpty>No US-listed security matches "{q.trim()}".</CommandEmpty>}
              <CommandGroup heading="Open directly">
                <CommandItem value={`open ${typed}`} onSelect={() => go(typed)}><ArrowRight /> {typed}</CommandItem>
              </CommandGroup>
            </>
          ) : (
            Object.entries(SUGGEST).map(([group, list]) => (
              <CommandGroup key={group} heading={`Popular ${group.toLowerCase()}`}>
                {list.map(([s, name]) => (
                  <CommandItem key={s} value={s} onSelect={() => go(s)} className="gap-3">
                    <CompanyLogo symbol={s} name={name} size={22} />
                    <span className="w-14 font-medium">{s}</span><span className="text-muted-foreground">{name}</span>
                  </CommandItem>
                ))}
              </CommandGroup>
            ))
          )}
        </CommandList>
      </Command>
    </div>
  )
}
