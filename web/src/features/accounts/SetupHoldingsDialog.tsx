import { $api } from '@/api/query'
import { fmt } from '@/components/charts/format'
import { CompanyLogo } from '@/components/CompanyLogo'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { AddHoldingForm, CsvImport, RemoveHoldingButton } from './editing'

type Props = { account: { id: number; accountName: string } | null; onClose: () => void }

/**
 * Second step after creating an account: fill it, either one holding at a time or from a CSV of trades
 * (checked first, then imported). What is already in the account is listed underneath, removable.
 */
export function SetupHoldingsDialog({ account, onClose }: Props) {
  const accountId = account?.id ?? 0
  const portfolio = $api.useQuery('get', '/api/v1/accounts/{accountId}/portfolio', { params: { path: { accountId } } }, { enabled: accountId > 0 })
  const holdings = [...(portfolio.data?.holdings ?? [])].sort((a, b) => b.currentValue - a.currentValue)

  return (
    <Dialog open={account !== null} onOpenChange={(o) => { if (!o) onClose() }}>
      <DialogContent className="max-h-[90svh] overflow-y-auto sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>Add what {account?.accountName ?? 'this account'} holds</DialogTitle>
          <DialogDescription>Enter holdings one by one, or upload your trades as a CSV. You can change them later in Account settings.</DialogDescription>
        </DialogHeader>

        <Tabs defaultValue="manual">
          <TabsList className="grid w-full grid-cols-2">
            <TabsTrigger value="manual">One by one</TabsTrigger>
            <TabsTrigger value="csv">Upload CSV</TabsTrigger>
          </TabsList>
          <TabsContent value="manual" className="pt-3">{accountId > 0 && <AddHoldingForm accountId={accountId} />}</TabsContent>
          <TabsContent value="csv" className="pt-3">
            <p className="mb-3 text-sm text-muted-foreground">One row per trade. We check the file first and list any problem rows; only then is anything saved.</p>
            {accountId > 0 && <CsvImport accountId={accountId} />}
          </TabsContent>
        </Tabs>

        <div className="border-t pt-3">
          <p className="mb-1 text-xs font-medium text-muted-foreground uppercase">In this account{holdings.length ? ` · ${holdings.length} · ${fmt.usd(portfolio.data?.totalHoldingsValue)}` : ''}</p>
          {holdings.length ? (
            <ul className="max-h-56 divide-y overflow-y-auto">
              {holdings.map((h) => (
                <li key={h.symbol} className="flex items-center gap-3 py-1.5 text-sm">
                  <CompanyLogo symbol={h.symbol} name={h.name} url={h.logoUrl} size={20} />
                  <span className="w-14 font-medium">{h.symbol}</span>
                  <span className="min-w-0 flex-1 truncate text-muted-foreground">{h.name}</span>
                  <span className="tabular-nums">{h.quantity} sh</span>
                  <RemoveHoldingButton accountId={accountId} symbol={h.symbol} />
                </li>
              ))}
            </ul>
          ) : <p className="py-2 text-sm text-muted-foreground">Nothing yet.</p>}
        </div>

        <DialogFooter>
          <Button variant={holdings.length ? 'default' : 'outline'} onClick={onClose}>{holdings.length ? 'Done' : 'Skip for now'}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
