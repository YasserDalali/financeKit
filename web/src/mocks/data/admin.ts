import type { Schema } from '@/api/types'

export const dataStatus = (): Schema<'DataStatusResponse'> => ({
  resources: [
    ['prices', ['alpaca', 'tiingo', 'yahoo'], 71, 2], ['statements', ['sec', 'finnhub', 'yahoo'], 46, 0], ['profile', ['sec', 'finnhub', 'yahoo'], 71, 0],
    ['us_macro', ['bls', 'bea', 'treasury', 'nyfed', 'fred'], 6, 1], ['fund_holdings', ['sec', 'yahoo'], 25, 25], ['insiders', ['sec', 'finnhub'], 12, 0],
  ].map(([resource, layers, storedKeys, staleKeys]) => ({ resource: resource as string, layers: layers as string[], storedKeys: storedKeys as number, staleKeys: staleKeys as number, lastSuccess: new Date(Date.now() - 36e5).toISOString() })),
  budgets: [
    { source: 'tiingo', usedToday: 140, usedThisMonth: 312, perMinute: 0, perDay: 1000, perMonth: 0 },
    { source: 'finnhub', usedToday: 55, usedThisMonth: 410, perMinute: 60, perDay: 0, perMonth: 0 },
    { source: 'bls', usedToday: 12, usedThisMonth: 40, perMinute: 0, perDay: 500, perMonth: 0 },
    { source: 'comtrade', usedToday: 88, usedThisMonth: 300, perMinute: 0, perDay: 100, perMonth: 0 },
  ],
})
