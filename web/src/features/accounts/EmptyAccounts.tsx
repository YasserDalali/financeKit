import { Wallet } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { CreateAccountDialog } from './dialogs'
import { useCreateSample } from './useCreateSample'

/** Shown wherever the user has no account yet: make one, or try a randomized test portfolio. */
export function EmptyAccounts() {
  const sample = useCreateSample()
  return (
    <Card className="border-dashed">
      <CardContent className="flex flex-col items-center gap-4 py-10 text-center">
        <span className="grid size-12 place-items-center rounded-full bg-accent text-accent-foreground"><Wallet className="size-5" /></span>
        <div className="space-y-1.5">
          <h2 className="text-lg font-medium tracking-[-0.01em]">No accounts yet</h2>
          <p className="max-w-md text-sm text-muted-foreground">Create an account for your holdings, or open a test portfolio of random stocks and funds with a year of history to explore the app.</p>
        </div>
        <div className="flex flex-wrap justify-center gap-2">
          <CreateAccountDialog />
          <Button variant="outline" disabled={sample.isPending} onClick={() => sample.mutate({})}>{sample.isPending ? 'Building…' : 'Create test portfolio'}</Button>
          <Button variant="outline" disabled>Connect portfolio · Coming soon</Button>
        </div>
      </CardContent>
    </Card>
  )
}
