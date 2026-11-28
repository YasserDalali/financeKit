import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { $api, queryClient } from '@/api/query'
import { ChartCard } from '@/components/charts/ChartCard'
import { fmt } from '@/components/charts/format'
import { CompanyLogo } from '@/components/CompanyLogo'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { BAND_LABEL } from '@/features/risk-profile/labels'
import { AddHoldingDialog, CsvImport, RemoveHoldingButton } from './editing'
import { useAccountId } from './useAccountId'

/** Everything you can change about one account: its name, its positions (by hand or CSV), its risk tolerance, and deleting it. */
export default function AccountSettingsPage() {
  const accountId = useAccountId()
  const navigate = useNavigate()
  const account = $api.useQuery('get', '/api/v1/accounts/{id}', { params: { path: { id: accountId } } })
  const portfolio = $api.useQuery('get', '/api/v1/accounts/{accountId}/portfolio', { params: { path: { accountId } } })
  const profile = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk-profile', { params: { path: { accountId } } }, { retry: false })

  const [name, setName] = useState('')
  useEffect(() => { if (account.data) setName(account.data.accountName) }, [account.data])
  const rename = $api.useMutation('patch', '/api/v1/accounts/{id}', {
    onSuccess: () => { queryClient.invalidateQueries(); toast.success('Name saved') },
    onError: (e) => toast.error(e?.message ?? 'Could not rename the account.'),
  })
  const trimmed = name.trim()

  const [confirm, setConfirm] = useState(false)
  const remove = $api.useMutation('delete', '/api/v1/accounts/{id}', {
    onSuccess: () => { queryClient.invalidateQueries(); toast.success('Account deleted'); navigate('/accounts') },
    onError: (e) => toast.error(e?.message ?? 'Could not delete the account.'),
  })

  const holdings = [...(portfolio.data?.holdings ?? [])].sort((a, b) => b.currentValue - a.currentValue)

  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
      <ChartCard className="lg:col-span-8 lg:row-span-3" title="Positions" description={`${holdings.length} holdings · ${fmt.usd(portfolio.data?.totalHoldingsValue)}`}
        loading={portfolio.isPending} error={portfolio.isError} action={<AddHoldingDialog accountId={accountId} />}>
        {holdings.length ? (
          <ul className="divide-y">
            {holdings.map((h) => (
              <li key={h.symbol} className="flex items-center gap-3 py-2">
                <CompanyLogo symbol={h.symbol} name={h.name} url={h.logoUrl} size={24} />
                <Link to={`/securities/${h.symbol}`} className="min-w-0 flex-1"><span className="block font-medium hover:text-primary">{h.symbol}</span><span className="block truncate text-xs text-muted-foreground">{h.name}</span></Link>
                <span className="hidden w-20 text-right text-sm tabular-nums sm:block">{h.quantity} sh</span>
                <span className="w-24 text-right text-sm tabular-nums">{fmt.usd(h.currentValue)}</span>
                <RemoveHoldingButton accountId={accountId} symbol={h.symbol} />
              </li>
            ))}
          </ul>
        ) : <p className="py-6 text-sm text-muted-foreground">No holdings yet. Add one, or import your trades below.</p>}
        <div className="mt-auto border-t pt-4"><CsvImport accountId={accountId} /></div>
      </ChartCard>

      <ChartCard className="lg:col-span-4" title="Name">
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); if (trimmed) rename.mutate({ params: { path: { id: accountId } }, body: { accountName: trimmed } }) }}>
          <Input aria-label="Account name" maxLength={100} value={name} onChange={(e) => setName(e.target.value)} />
          <Button type="submit" variant="outline" disabled={!trimmed || trimmed === account.data?.accountName || rename.isPending}>Save</Button>
        </form>
      </ChartCard>

      <ChartCard className="lg:col-span-4" info="riskFit" title="Risk tolerance">
        <p className="text-sm">{profile.data ? <>{BAND_LABEL[profile.data.band]} tolerance</> : <span className="text-muted-foreground">Not set yet.</span>}</p>
        <Button variant="outline" size="sm" className="mt-3 self-start" asChild><Link to="?wizard=1">{profile.data ? 'Retake the questions' : 'Set risk tolerance'}</Link></Button>
      </ChartCard>

      <ChartCard className="lg:col-span-4" title="Delete account">
        <p className="text-sm text-muted-foreground">Removes the account, its trades and its risk profile. Market data is kept.</p>
        <Dialog open={confirm} onOpenChange={setConfirm}>
          <DialogTrigger asChild><Button variant="destructive" size="sm" className="mt-3 self-start">Delete account</Button></DialogTrigger>
          <DialogContent className="sm:max-w-sm">
            <DialogHeader><DialogTitle>Delete {account.data?.accountName}?</DialogTitle><DialogDescription>Its {holdings.length} holdings, trade history and risk profile are deleted. This cannot be undone.</DialogDescription></DialogHeader>
            <DialogFooter>
              <Button variant="outline" onClick={() => setConfirm(false)}>Keep it</Button>
              <Button variant="destructive" disabled={remove.isPending} onClick={() => remove.mutate({ params: { path: { id: accountId } } })}>Delete account</Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </ChartCard>
    </div>
  )
}
