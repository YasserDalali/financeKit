import { Outlet } from 'react-router'
import { $api } from '@/api/query'
import { CompanyLogo } from '@/components/CompanyLogo'
import { PageHeader } from '@/components/PageHeader'
import { SubNav } from '@/components/SubNav'
import { useSymbol } from '@/features/accounts/useAccountId'

export function SecurityLayout() {
  const symbol = useSymbol()
  const profile = $api.useQuery('get', '/api/v1/market/{symbol}/profile', { params: { path: { symbol } } })
  const fund = profile.data?.type === 'FUND'
  const base = `/securities/${symbol}`
  return (
    <div className="space-y-6">
      <PageHeader leading={<CompanyLogo symbol={symbol} name={profile.data?.name} url={profile.data?.logoUrl ?? null} size={36} />} title={symbol} description={profile.data?.name} />
      <SubNav items={[
        { to: base, label: 'Overview', end: true }, { to: `${base}/fundamentals`, label: 'Fundamentals' },
        ...(fund ? [{ to: `${base}/holdings`, label: 'Fund holdings' }] : [{ to: `${base}/valuation`, label: 'Valuation' }]),
        { to: `${base}/intel`, label: 'Intel' },
      ]} />
      <Outlet />
    </div>
  )
}
