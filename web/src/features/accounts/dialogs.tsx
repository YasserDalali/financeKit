import { useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { useCreateSample } from './useCreateSample'
import { SetupHoldingsDialog } from './SetupHoldingsDialog'
import { setSelectedAccount } from '@/app/account'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { toast } from 'sonner'
import { $api, queryClient } from '@/api/query'
import { zAccountCreateRequest } from '@/api/zod/zod.gen'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { Field, FieldError, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { errorMessage } from '@/lib/errors'

const failed = (e: unknown) => toast.error(errorMessage(e, 'Could not create the account.'))

function Shell({ trigger, title, description, open, setOpen, children }: { trigger: ReactNode; title: string; description: string; open: boolean; setOpen: (o: boolean) => void; children: ReactNode }) {
  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>{trigger}</DialogTrigger>
      <DialogContent className="sm:max-w-sm">
        <DialogHeader><DialogTitle>{title}</DialogTitle><DialogDescription>{description}</DialogDescription></DialogHeader>
        {children}
      </DialogContent>
    </Dialog>
  )
}

export function CreateAccountDialog() {
  const [open, setOpen] = useState(false)
  const form = useForm({ resolver: zodResolver(zAccountCreateRequest), defaultValues: { accountName: '', initialDeposit: 0 } })
  const navigate = useNavigate()
  const sample = useCreateSample(() => setOpen(false))
  // Step 2: right after the account exists, a second modal fills it (one by one or CSV).
  const [created, setCreated] = useState<{ id: number; accountName: string } | null>(null)
  const m = $api.useMutation('post', '/api/v1/accounts', {
    onSuccess: (a) => {
      setSelectedAccount(a.id); form.reset()
      queryClient.invalidateQueries(); setOpen(false); setCreated({ id: a.id, accountName: a.accountName })
    },
    onError: failed,
  })
  const finish = () => {
    if (!created) return
    const id = created.id
    setCreated(null); navigate(`/accounts/${id}`)
    // Prompt, never block: the account is usable whether or not the wizard is taken.
    toast.success('Account ready', { description: 'Set its risk tolerance now? It takes about 4 minutes.', duration: 12000,
      action: { label: 'Start', onClick: () => navigate(`/accounts/${id}/risk?wizard=1`) } })
  }
  const e = form.formState.errors
  return (
    <>
    <Shell open={open} setOpen={setOpen} trigger={<Button>New account</Button>} title="New account" description="Name it first. Next you add its holdings, one by one or from a CSV.">
      <form onSubmit={form.handleSubmit((body) => m.mutate({ body }))} noValidate>
        <FieldGroup>
          <Field data-invalid={!!e.accountName}><FieldLabel htmlFor="name">Name</FieldLabel><Input id="name" {...form.register('accountName')} /><FieldError errors={[e.accountName]} /></Field>
          <Field data-invalid={!!e.initialDeposit}><FieldLabel htmlFor="dep">Cash (USD)</FieldLabel><Input id="dep" type="number" step="0.01" {...form.register('initialDeposit', { valueAsNumber: true })} /><FieldError errors={[e.initialDeposit]} /></Field>
          <DialogFooter><Button type="submit" disabled={m.isPending}>{m.isPending ? 'Creating…' : 'Next: add holdings'}</Button></DialogFooter>
        </FieldGroup>
      </form>
      <div className="flex items-center justify-between gap-3 border-t pt-4 text-sm">
        <span className="text-muted-foreground">Or</span>
        <div className="flex flex-wrap justify-end gap-2">
          <Button type="button" variant="outline" disabled>Connect portfolio · Coming soon</Button>
          <Button type="button" variant="outline" disabled={sample.isPending} onClick={() => sample.mutate({})}>{sample.isPending ? 'Building…' : 'Create test portfolio'}</Button>
        </div>
      </div>
    </Shell>
    <SetupHoldingsDialog account={created} onClose={finish} />
    </>
  )
}
