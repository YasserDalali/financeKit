import { useRef, useState, type ReactNode } from 'react'
import { Download, Plus, Trash2, Upload } from 'lucide-react'
import { toast } from 'sonner'
import { $api, queryClient } from '@/api/query'
import type { Schema } from '@/api/types'
import { CompanyLogo } from '@/components/CompanyLogo'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { Field, FieldDescription, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { useDebounced } from '@/lib/debounce'

/** Holdings feed nearly every page, so after any edit refetch everything. */
const refresh = () => queryClient.invalidateQueries()
const today = () => new Date().toISOString().slice(0, 10)
const message = (e: unknown, fallback: string) => (e as { message?: string } | null)?.message ?? fallback

/** Type a ticker or company name, pick a result. */
function SymbolPicker({ value, onChange }: { value: string; onChange: (s: string) => void }) {
  const [q, setQ] = useState(value)
  const term = useDebounced(q.trim(), 200)
  const picked = value !== '' && q === value
  const search = $api.useQuery('get', '/api/v1/securities/search', { params: { query: { q: term, limit: 6 } } }, { enabled: term.length > 0 && !picked })
  const results = picked ? [] : search.data?.results ?? []
  return (
    <div className="relative">
      <Input id="symbol" autoComplete="off" placeholder="Ticker or company, e.g. AAPL" value={q} onChange={(e) => { setQ(e.target.value); onChange('') }} aria-describedby="symbol-hint" />
      {results.length > 0 && (
        <ul role="listbox" className="absolute inset-x-0 top-full z-50 mt-1 max-h-60 overflow-auto rounded-md border bg-popover p-1 shadow-md">
          {results.map((r) => (
            <li key={r.symbol}>
              <button type="button" role="option" aria-selected={false} onClick={() => { setQ(r.symbol); onChange(r.symbol) }}
                className="flex w-full items-center gap-2 rounded-sm px-2 py-1.5 text-left text-sm hover:bg-accent">
                <CompanyLogo symbol={r.symbol} name={r.name} url={r.logoUrl ?? null} size={18} />
                <span className="w-14 font-medium">{r.symbol}</span><span className="truncate text-muted-foreground">{r.name}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/**
 * The add-a-purchase form on its own: symbol, shares, date, and the price (blank = that day's close).
 * Used inside the Add holding dialog and inline in the new-account setup.
 */
export function AddHoldingForm({ accountId, onAdded, onCancel }: { accountId: number; onAdded?: () => void; onCancel?: () => void }) {
  const [symbol, setSymbol] = useState('')
  const [quantity, setQuantity] = useState('')
  const [date, setDate] = useState(today())
  const [price, setPrice] = useState('')
  const [round, setRound] = useState(0) // remounts the symbol picker after each add
  const reset = () => { setSymbol(''); setQuantity(''); setDate(today()); setPrice(''); setRound((r) => r + 1) }
  const m = $api.useMutation('post', '/api/v1/accounts/{accountId}/holdings', {
    onSuccess: (t) => { refresh(); toast.success(`Added ${t.quantity} ${t.symbol}`, { description: `Bought at ${t.unitPrice.toFixed(2)} USD on ${t.transactionDate.slice(0, 10)}.` }); reset(); onAdded?.() },
    onError: (e) => toast.error(e?.code === 'DATA_UNAVAILABLE' ? 'No stored price for that day. Enter the price you paid.' : e?.code === 'NOT_FOUND' ? 'We could not find that symbol.' : message(e, 'Could not add the holding.')),
  })
  const qty = Number(quantity)
  const valid = symbol !== '' && Number.isInteger(qty) && qty >= 1 && date <= today() && (price === '' || Number(price) > 0)
  const submit = () => {
    const body: Schema<'HoldingCreateRequest'> = { symbol, quantity: qty, date, ...(price ? { unitPrice: Number(price) } : {}) }
    m.mutate({ params: { path: { accountId } }, body })
  }
  return (
    <form onSubmit={(e) => { e.preventDefault(); if (valid) submit() }} noValidate>
      <FieldGroup>
        <Field><FieldLabel htmlFor="symbol">Security</FieldLabel><SymbolPicker key={round} value={symbol} onChange={setSymbol} />
          <FieldDescription id="symbol-hint">{symbol ? `Selected: ${symbol}` : 'Type, then pick one from the list.'}</FieldDescription></Field>
        <div className="grid grid-cols-2 gap-4">
          <Field><FieldLabel htmlFor="qty">Shares</FieldLabel><Input id="qty" type="number" min={1} step={1} inputMode="numeric" value={quantity} onChange={(e) => setQuantity(e.target.value)} /></Field>
          <Field><FieldLabel htmlFor="date">Bought on</FieldLabel><Input id="date" type="date" max={today()} value={date} onChange={(e) => setDate(e.target.value)} /></Field>
        </div>
        <Field><FieldLabel htmlFor="price">Price per share (USD)</FieldLabel>
          <Input id="price" type="number" min={0} step="0.01" inputMode="decimal" placeholder="Leave blank to use that day's close" value={price} onChange={(e) => setPrice(e.target.value)} /></Field>
        <div className="flex justify-end gap-2">
          {onCancel && <Button type="button" variant="outline" onClick={onCancel}>Cancel</Button>}
          <Button type="submit" disabled={!valid || m.isPending}>{m.isPending ? 'Adding…' : 'Add holding'}</Button>
        </div>
      </FieldGroup>
    </form>
  )
}

/** Records one purchase from a dialog. */
export function AddHoldingDialog({ accountId, trigger }: { accountId: number; trigger?: ReactNode }) {
  const [open, setOpen] = useState(false)
  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>{trigger ?? <Button size="sm"><Plus /> Add holding</Button>}</DialogTrigger>
      <DialogContent className="sm:max-w-md">
        <DialogHeader><DialogTitle>Add holding</DialogTitle><DialogDescription>Record a purchase. It shows up in holdings, history and every risk number.</DialogDescription></DialogHeader>
        {open && <AddHoldingForm accountId={accountId} onAdded={() => setOpen(false)} onCancel={() => setOpen(false)} />}
      </DialogContent>
    </Dialog>
  )
}

/** Removes a whole position after a confirmation that says what is lost. */
export function RemoveHoldingButton({ accountId, symbol }: { accountId: number; symbol: string }) {
  const [open, setOpen] = useState(false)
  const m = $api.useMutation('delete', '/api/v1/accounts/{accountId}/holdings/{symbol}', {
    onSuccess: () => { refresh(); toast.success(`${symbol} removed`); setOpen(false) },
    onError: (e) => toast.error(message(e, `Could not remove ${symbol}.`)),
  })
  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild><Button size="icon" variant="ghost" className="size-8 text-muted-foreground hover:text-negative" aria-label={`Remove ${symbol}`}><Trash2 /></Button></DialogTrigger>
      <DialogContent className="sm:max-w-sm">
        <DialogHeader><DialogTitle>Remove {symbol}?</DialogTitle><DialogDescription>This deletes the position and its purchase history from this account. It cannot be undone.</DialogDescription></DialogHeader>
        <DialogFooter>
          <Button variant="outline" onClick={() => setOpen(false)}>Keep it</Button>
          <Button variant="destructive" disabled={m.isPending} onClick={() => m.mutate({ params: { path: { accountId, symbol } } })}>Remove {symbol}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

export const CSV_HEADER = 'date,symbol,side,quantity,price'
const TEMPLATE = `${CSV_HEADER}\n2025-01-15,AAPL,BUY,10,185.20\n2025-03-03,SPY,BUY,5,512.40\n2025-06-10,AAPL,SELL,2,201.10\n`

export function CsvTemplateLink() {
  return (
    <a href={`data:text/csv;charset=utf-8,${encodeURIComponent(TEMPLATE)}`} download="finrisk-import-template.csv" className="inline-flex items-center gap-1 text-sm text-primary hover:underline">
      <Download className="size-3.5" /> Template
    </a>
  )
}

const rows = (n: number) => `${n} ${n === 1 ? 'row' : 'rows'}`
const form = (file: File) => { const f = new FormData(); f.append('file', file); return f }

/** Import trades from a CSV: the server checks the file first (dry run), then you confirm. */
export function CsvImport({ accountId }: { accountId: number }) {
  const input = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const check = $api.useMutation('post', '/api/v1/accounts/{accountId}/import')
  const save = $api.useMutation('post', '/api/v1/accounts/{accountId}/import', {
    onSuccess: (r) => { refresh(); toast.success(`Imported ${rows(r.imported)}`); setFile(null); check.reset() },
    onError: (e) => toast.error(message(e, 'Import failed.')),
  })
  const send = (f: File, dryRun: boolean) => (dryRun ? check : save).mutate({ params: { path: { accountId }, query: { dryRun } }, body: form(f) as never })
  const report = check.data
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-3">
        <input ref={input} type="file" accept=".csv,text/csv" className="sr-only" aria-label="CSV file"
          onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ''; if (f) { setFile(f); send(f, true) } }} />
        <Button type="button" variant="outline" size="sm" onClick={() => input.current?.click()}><Upload /> {file ? 'Choose another file' : 'Import CSV'}</Button>
        <CsvTemplateLink />
        <span className="text-xs text-muted-foreground">Columns: {CSV_HEADER}</span>
      </div>
      {file && (
        <div className="rounded-md border p-3 text-sm">
          <p className="font-medium">{file.name}</p>
          {check.isPending ? <p className="text-muted-foreground">Checking…</p> : check.isError ? <p className="text-negative">{message(check.error, 'Could not read the file.')}</p> : report && (
            <>
              <p className="text-muted-foreground">{rows(report.imported)} ready{report.errors.length ? `, ${report.errors.length} with problems (they will be skipped)` : ''}.</p>
              {report.errors.length > 0 && (
                <ul className="mt-2 max-h-40 space-y-1 overflow-auto text-xs">
                  {report.errors.map((e) => <li key={e.row}><span className="font-medium">Line {e.row}:</span> {e.message}</li>)}
                </ul>
              )}
              <div className="mt-3 flex gap-2">
                <Button size="sm" disabled={!report.imported || save.isPending} onClick={() => send(file, false)}>{save.isPending ? 'Importing…' : `Import ${rows(report.imported)}`}</Button>
                <Button size="sm" variant="ghost" onClick={() => { setFile(null); check.reset() }}>Cancel</Button>
              </div>
            </>
          )}
        </div>
      )}
    </div>
  )
}
