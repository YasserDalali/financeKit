import type { Schema } from '@/api/types'

const now = () => new Date().toISOString()

export const freshness = (source = 'placeholder'): Schema<'Freshness'> => ({ source, fetchedAt: now(), stale: false })

export const me: Schema<'MeResponse'> = { id: 1, email: 'investor@example.com', displayName: 'Demo Investor', role: 'ADMIN' }

export const accounts: Schema<'AccountResponse'>[] = [
  { id: 1, userId: 1, accountName: 'Long-term growth', cashBalance: 12500, currency: 'USD', createdAt: '2025-01-15T10:00:00Z' },
  { id: 2, userId: 1, accountName: 'Dividend income', cashBalance: 4200, currency: 'USD', createdAt: '2025-06-02T10:00:00Z' },
]
