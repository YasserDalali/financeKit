import { PageHeader } from '@/components/PageHeader'
import { StatGrid } from '@/components/StatGrid'
import { Button } from '@/components/ui/button'
import { useMe, useSignOut } from '@/app/session'

export default function SettingsPage() {
  const me = useMe()
  const signOut = useSignOut()
  return (
    <div className="space-y-6">
      <PageHeader title="Settings" description="Your profile." actions={<Button variant="outline" onClick={signOut}>Sign out</Button>} />
      <StatGrid className="sm:grid-cols-3" items={[
        { label: 'Name', value: me.data?.displayName ?? '…' },
        { label: 'Email', value: <span className="text-base">{me.data?.email ?? '…'}</span> },
        { label: 'Role', value: me.data?.role === 'ADMIN' ? 'Admin' : 'Investor' },
      ]} />
    </div>
  )
}
