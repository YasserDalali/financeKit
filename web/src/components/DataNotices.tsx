import { TriangleAlert } from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import type { Schema } from '@/api/types'

/** Lists inputs an analytic could not get fresh (stale) or at all (missing). Renders nothing when the list is empty. */
export function DataNotices({ notices }: { notices?: Schema<'DataNotice'>[] | null }) {
  if (!notices?.length) return null
  const missing = notices.filter((n) => n.missing)
  const stale = notices.filter((n) => !n.missing && n.stale)
  return (
    <Alert>
      <TriangleAlert />
      <AlertTitle>{missing.length ? 'Some data is missing' : 'Some data is not up to date'}</AlertTitle>
      <AlertDescription>
        {missing.length > 0 && <p>No {missing.map((n) => `${n.symbol} ${n.resource}`).join(', ')} yet, so numbers that need them are left empty.</p>}
        {stale.length > 0 && <p>Live {stale.map((n) => `${n.symbol} ${n.resource}`).join(', ')} could not be loaded, so the last saved copy is used. Numbers may be slightly behind.</p>}
      </AlertDescription>
    </Alert>
  )
}
