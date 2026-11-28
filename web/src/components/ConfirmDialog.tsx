import { useState, type ReactNode } from 'react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'

type Props = { trigger: ReactNode; title: string; description: ReactNode; confirm: string; cancel?: string; busy?: boolean; onConfirm: (close: () => void) => void }

/** Asks before something that cannot be undone. The caller closes it (via `close`) once the action succeeds. */
export function ConfirmDialog({ trigger, title, description, confirm, cancel = 'Keep it', busy, onConfirm }: Props) {
  const [open, setOpen] = useState(false)
  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>{trigger}</DialogTrigger>
      <DialogContent className="sm:max-w-sm">
        <DialogHeader><DialogTitle>{title}</DialogTitle><DialogDescription>{description}</DialogDescription></DialogHeader>
        <DialogFooter>
          <Button variant="outline" onClick={() => setOpen(false)}>{cancel}</Button>
          <Button variant="destructive" disabled={busy} onClick={() => onConfirm(() => setOpen(false))}>{confirm}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
