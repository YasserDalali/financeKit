import type { Schema } from '@/api/types'
import { accounts } from './fixtures'
import { lastClose, POSITIONS, prices } from './universe'

/** Placeholder versions of the holdings-editing endpoints, so the demo works offline. Positions live in POSITIONS: [symbol, quantity, average cost]. */

const SYMBOL = /^[A-Za-z0-9.-]{1,15}$/
const closeOn = (symbol: string, date?: string) => {
  const series = prices(symbol)
  return date ? (series.filter((p) => p.date <= date).at(-1) ?? series[0]).close : lastClose(symbol)
}

function buy(accountId: number, symbol: string, quantity: number, price: number) {
  const list = (POSITIONS[accountId] ??= [])
  const i = list.findIndex(([s]) => s === symbol)
  if (i < 0) list.push([symbol, quantity, price])
  else { const [, q, c] = list[i]; list[i] = [symbol, q + quantity, (q * c + quantity * price) / (q + quantity)] }
}

export function addHolding(accountId: number, b: Schema<'HoldingCreateRequest'>): Schema<'TransactionResponse'> {
  const symbol = b.symbol.toUpperCase(), unitPrice = b.unitPrice ?? closeOn(symbol, b.date)
  buy(accountId, symbol, b.quantity, unitPrice)
  return { id: Date.now(), accountId, symbol, transactionType: 'BUY', quantity: b.quantity, unitPrice, totalAmount: +(unitPrice * b.quantity).toFixed(2), currency: 'USD', transactionDate: `${b.date ?? new Date().toISOString().slice(0, 10)}T15:00:00Z` }
}

export function removeHolding(accountId: number, symbol: string) {
  POSITIONS[accountId] = (POSITIONS[accountId] ?? []).filter(([s]) => s !== symbol.toUpperCase())
}

/** CSV columns: date,symbol,side,quantity,price (header required). Bad rows are reported and skipped. */
export function importCsv(accountId: number, text: string, dryRun: boolean): Schema<'ImportResponse'> {
  const lines = text.split(/\r?\n/).map((l) => l.trim())
  const header = lines[0]?.toLowerCase().replace(/\s/g, '')
  if (header !== 'date,symbol,side,quantity,price') return { imported: 0, dryRun, errors: [{ row: 1, message: 'The first line must be: date,symbol,side,quantity,price' }] }
  const errors: Schema<'ImportError'>[] = []
  const good: [string, 'BUY' | 'SELL', number, number][] = []
  const held = new Map((POSITIONS[accountId] ?? []).map(([s, q]) => [s, q]))
  lines.slice(1).forEach((line, k) => {
    const row = k + 2
    if (!line) return
    const [date, symbol, side, qty, price] = line.split(',').map((c) => c.trim())
    const q = Number(qty), p = Number(price), S = symbol?.toUpperCase(), sd = side?.toUpperCase()
    const d = new Date(`${date}T00:00:00Z`)
    const realDate = /^\d{4}-\d{2}-\d{2}$/.test(date ?? '') && !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === date
    const problem = !realDate ? 'Date must be a real day like 2025-03-14'
      : !SYMBOL.test(symbol ?? '') ? 'Symbol is not valid'
      : sd !== 'BUY' && sd !== 'SELL' ? 'Side must be BUY or SELL'
      : !Number.isInteger(q) || q < 1 ? 'Quantity must be a whole number above 0'
      : !(p > 0) ? 'Price must be above 0'
      : sd === 'SELL' && (held.get(S) ?? 0) < q ? `Sells more ${S} than the account holds`
      : null
    if (problem) { errors.push({ row, message: problem }); return }
    held.set(S, (held.get(S) ?? 0) + (sd === 'BUY' ? q : -q))
    good.push([S, sd as 'BUY' | 'SELL', q, p])
  })
  if (!dryRun) for (const [s, side, q, p] of good) {
    if (side === 'BUY') buy(accountId, s, q, p)
    else POSITIONS[accountId] = (POSITIONS[accountId] ?? []).map((x): [string, number, number] => (x[0] === s ? [s, x[1] - q, x[2]] : x)).filter((x) => x[1] > 0)
  }
  return { imported: good.length, dryRun, errors }
}

export function renameAccount(id: number, accountName: string) {
  const a = accounts.find((x) => x.id === id)
  if (a) a.accountName = accountName
  return a
}

export function deleteAccount(id: number) {
  const i = accounts.findIndex((x) => x.id === id)
  if (i >= 0) accounts.splice(i, 1)
  delete POSITIONS[id]
  return i >= 0
}
