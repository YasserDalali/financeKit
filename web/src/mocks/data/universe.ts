import type { Schema } from '@/api/types'
import { hashSymbol, priceWalk, seeded } from './series'

type Sec = { symbol: string; name: string; type: 'STOCK' | 'ETF'; sector: Schema<'Sector'>; industry: string; start: number }

export const SECURITIES: Sec[] = [
  { symbol: 'AAPL', name: 'Apple Inc.', type: 'STOCK', sector: 'INFORMATION_TECHNOLOGY', industry: 'Consumer electronics', start: 190 },
  { symbol: 'MSFT', name: 'Microsoft Corp.', type: 'STOCK', sector: 'INFORMATION_TECHNOLOGY', industry: 'Software', start: 410 },
  { symbol: 'NVDA', name: 'NVIDIA Corp.', type: 'STOCK', sector: 'INFORMATION_TECHNOLOGY', industry: 'Semiconductors', start: 120 },
  { symbol: 'JPM', name: 'JPMorgan Chase & Co.', type: 'STOCK', sector: 'FINANCIALS', industry: 'Banks', start: 200 },
  { symbol: 'XOM', name: 'Exxon Mobil Corp.', type: 'STOCK', sector: 'ENERGY', industry: 'Oil & gas', start: 110 },
  { symbol: 'KO', name: 'Coca-Cola Co.', type: 'STOCK', sector: 'CONSUMER_STAPLES', industry: 'Beverages', start: 62 },
  { symbol: 'JNJ', name: 'Johnson & Johnson', type: 'STOCK', sector: 'HEALTH_CARE', industry: 'Pharmaceuticals', start: 155 },
  { symbol: 'SPY', name: 'SPDR S&P 500 ETF', type: 'ETF', sector: 'UNKNOWN', industry: 'Large blend', start: 520 },
  { symbol: 'QQQ', name: 'Invesco QQQ Trust', type: 'ETF', sector: 'UNKNOWN', industry: 'Large growth', start: 450 },
  { symbol: 'VNQ', name: 'Vanguard Real Estate ETF', type: 'ETF', sector: 'REAL_ESTATE', industry: 'Real estate', start: 88 },
  { symbol: 'SCHD', name: 'Schwab US Dividend Equity ETF', type: 'ETF', sector: 'UNKNOWN', industry: 'Large value', start: 80 },
  { symbol: 'GLD', name: 'SPDR Gold Shares', type: 'ETF', sector: 'UNKNOWN', industry: 'Commodities', start: 215 },
]
export const sec = (s: string) => SECURITIES.find((x) => x.symbol === s.toUpperCase()) ?? { symbol: s.toUpperCase(), name: `${s.toUpperCase()} Corp.`, type: 'STOCK' as const, sector: 'INDUSTRIALS' as const, industry: 'Industrials', start: 100 }

const cache = new Map<string, { date: string; close: number }[]>()
/** Five years of placeholder closes per symbol (same every load). */
export const prices = (symbol: string) => {
  const s = sec(symbol)
  if (!cache.has(s.symbol)) cache.set(s.symbol, priceWalk(s.symbol, 1260, s.start / 0.9))
  return cache.get(s.symbol)!
}
export const lastClose = (symbol: string) => prices(symbol).at(-1)!.close

/** Account → [symbol, quantity, average cost]. */
export const POSITIONS: Record<number, [string, number, number][]> = {
  1: [['AAPL', 60, 165], ['MSFT', 25, 330], ['NVDA', 80, 70], ['JPM', 40, 150], ['XOM', 50, 105], ['SPY', 30, 450], ['QQQ', 20, 380], ['VNQ', 60, 85]],
  2: [['KO', 150, 58], ['JNJ', 50, 160], ['SCHD', 200, 72], ['GLD', 25, 180], ['SPY', 15, 470]],
}
// A new account starts empty, as on the real backend.
export const positions = (accountId: number) => POSITIONS[accountId] ?? []

export const returns = (closes: number[]) => closes.slice(1).map((c, i) => Math.log(c / closes[i]))
export const mean = (a: number[]) => a.reduce((s, x) => s + x, 0) / a.length
export const cov = (a: number[], b: number[]) => {
  const n = Math.min(a.length, b.length), ma = mean(a.slice(-n)), mb = mean(b.slice(-n))
  return a.slice(-n).reduce((s, x, i) => s + (x - ma) * (b.slice(-n)[i] - mb), 0) / (n - 1)
}
export const corr = (a: number[], b: number[]) => cov(a, b) / Math.sqrt(cov(a, a) * cov(b, b))

export const rnd = (key: string) => seeded(hashSymbol(key))

