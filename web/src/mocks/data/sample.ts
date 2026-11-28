import type { Schema } from '@/api/types'
import { accounts } from './fixtures'
import { lastClose, POSITIONS, prices, SECURITIES } from './universe'

const between = (a: number, b: number) => a + Math.random() * (b - a)

// Sample portfolios survive reloads in placeholder mode (localStorage), so the demo behaves like a real saved account.
const KEY = 'finrisk.mock.samples'
type Saved = { account: Schema<'AccountResponse'>; positions: [string, number, number][] }
const load = (): Saved[] => { try { return JSON.parse(localStorage.getItem(KEY) ?? '[]') as Saved[] } catch { return [] } }
load().forEach((s) => { if (!accounts.some((a) => a.id === s.account.id)) { accounts.push(s.account); POSITIONS[s.account.id] = s.positions } })

/** POST /accounts/sample: a new account with 6–10 random stocks and funds, random sizes, bought at a random day's close in the last year, plus a little cash. Different every call. */
export function createSample(): Schema<'AccountResponse'> {
  const n = 6 + Math.floor(Math.random() * 5)
  const picks = [...SECURITIES].sort(() => Math.random() - 0.5).slice(0, Math.min(n, SECURITIES.length))
  const id = Math.max(0, ...accounts.map((a) => a.id)) + 1
  POSITIONS[id] = picks.map((s) => {
    const closes = prices(s.symbol).slice(-252)
    const buyDay = closes[Math.floor(Math.random() * closes.length)]
    const quantity = Math.max(1, Math.round(between(2000, 9000) / lastClose(s.symbol)))
    return [s.symbol, quantity, buyDay.close]
  })
  const account: Schema<'AccountResponse'> = { id, userId: 1, accountName: 'Sample portfolio', cashBalance: Math.round(between(400, 2500)), currency: 'USD', createdAt: new Date().toISOString() }
  accounts.push(account)
  try { localStorage.setItem(KEY, JSON.stringify([...load(), { account, positions: POSITIONS[id] }])) } catch { /* ignore */ }
  return account
}
