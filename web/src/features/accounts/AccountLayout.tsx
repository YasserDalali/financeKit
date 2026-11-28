import { useEffect } from 'react'
import { Outlet, useLocation, useSearchParams } from 'react-router'
import { Gauge } from 'lucide-react'
import { $api } from '@/api/query'
import { setSelectedAccount } from '@/app/account'
import { fmt } from '@/components/charts/format'
import { PageHeader } from '@/components/PageHeader'
import { Button } from '@/components/ui/button'
import { BAND_LABEL, dismissedKey } from '@/features/risk-profile/labels'
import { RiskWizard } from '@/features/risk-profile/RiskWizard'
import { useAccountId } from './useAccountId'

/** Account pages share the header and the risk-tolerance wizard (opened with ?wizard=1). Opening an account makes it the remembered one. */
export function AccountLayout() {
  const id = useAccountId()
  const [params, setParams] = useSearchParams()
  const { pathname } = useLocation()
  const section = pathname.endsWith('/risk') ? 'Risk' : pathname.endsWith('/stress') ? 'Stress test' : pathname.endsWith('/settings') ? 'Account settings' : 'Holdings'
  const a = $api.useQuery('get', '/api/v1/accounts/{id}', { params: { path: { id } } })
  const profile = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk-profile', { params: { path: { accountId: id } } }, { retry: false })
  useEffect(() => { if (id) setSelectedAccount(id) }, [id])

  const open = params.get('wizard') === '1'
  const setOpen = (o: boolean) => {
    const next = new URLSearchParams(params)
    if (o) next.set('wizard', '1')
    else { next.delete('wizard'); if (!profile.data) try { localStorage.setItem(dismissedKey(id), '1') } catch { /* ignore */ } }
    setParams(next, { replace: true })
  }

  return (
    <div className="space-y-6">
      <PageHeader eyebrow={a.data?.accountName ?? 'Account'} title={section} description={a.data ? `Cash ${fmt.usd(a.data.cashBalance)} · opened ${fmt.date(a.data.createdAt)}` : undefined}
        actions={<Button variant="outline" onClick={() => setOpen(true)}><Gauge /> {profile.data ? `${BAND_LABEL[profile.data.band]} tolerance` : 'Set risk tolerance'}</Button>} />
      <Outlet />
      <RiskWizard accountId={id} accountName={a.data?.accountName} open={open} onOpenChange={setOpen} />
    </div>
  )
}
