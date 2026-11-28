import { useQueries } from '@tanstack/react-query'
import { Link } from 'react-router'
import { $api } from '@/api/query'
import { useActiveAccount } from '@/app/account'
import { Badge } from '@/components/ui/badge'
import { fmt, signClass } from '@/components/charts/format'
import { PageHeader } from '@/components/PageHeader'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { CreateAccountDialog } from './dialogs'
import { EmptyAccounts } from './EmptyAccounts'

export default function AccountsPage() {
  const accounts = $api.useQuery('get', '/api/v1/accounts')
  const list = accounts.data?.content ?? []
  const { account: active } = useActiveAccount()
  const each = (accountId: number) => ({ params: { path: { accountId } } })
  const portfolios = useQueries({ queries: list.map((a) => $api.queryOptions('get', '/api/v1/accounts/{accountId}/portfolio', each(a.id))) })
  const pnl = useQueries({ queries: list.map((a) => $api.queryOptions('get', '/api/v1/accounts/{accountId}/profit-loss', each(a.id))) })

  return (
    <div className="space-y-6">
      <PageHeader title="Accounts" description="Pick the account every page shows, or add a new one." actions={<CreateAccountDialog />} />
      {accounts.isPending ? <Skeleton className="h-40" /> : list.length === 0 ? <EmptyAccounts /> : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {list.map((a, i) => (
            <Link key={a.id} to={`/accounts/${a.id}`} className="group">
              <Card className={`transition-colors group-hover:border-primary ${a.id === active?.id ? 'border-primary' : ''}`}>
                <CardHeader>
                  <CardDescription>Opened {fmt.date(a.createdAt)}</CardDescription>
                  <CardTitle className="flex items-center gap-2 font-medium">{a.accountName}{a.id === active?.id && <Badge variant="secondary">Selected</Badge>}</CardTitle>
                </CardHeader>
                <CardContent className="grid grid-cols-3 gap-2 text-sm">
                  <div><p className="text-muted-foreground">Value</p><p className="tabular-nums">{fmt.usd(portfolios[i]?.data?.totalAccountValue)}</p></div>
                  <div><p className="text-muted-foreground">Cash</p><p className="tabular-nums">{fmt.usd(a.cashBalance)}</p></div>
                  <div><p className="text-muted-foreground">P&amp;L</p><p className={`tabular-nums ${signClass(pnl[i]?.data?.totalProfitLoss)}`}>{fmt.signedUsd(pnl[i]?.data?.totalProfitLoss)}</p></div>
                </CardContent>
              </Card>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
