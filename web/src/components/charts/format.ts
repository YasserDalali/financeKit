/** Number formatters shared by every chart, table and stat card. */
const usd0 = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 })
const usd2 = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumFractionDigits: 2 })
const compactUsd = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', notation: 'compact', maximumFractionDigits: 1 })
const compact = new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 })

const nil = (v: number | null | undefined): v is null | undefined => v === null || v === undefined || Number.isNaN(v)

export const fmt = {
  /** API enum value as words: "INFORMATION_TECHNOLOGY" → "Information technology". */
  label: (s?: string | null) => (s ? s.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase()) : '—'),
  usd: (v?: number | null) => (nil(v) ? '—' : Math.abs(v) >= 1000 ? usd0.format(v) : usd2.format(v)),
  usdCompact: (v?: number | null) => (nil(v) ? '—' : compactUsd.format(v)),
  num: (v?: number | null, digits = 2) => (nil(v) ? '—' : v.toFixed(digits)),
  compact: (v?: number | null) => (nil(v) ? '—' : compact.format(v)),
  /** 0.1234 → 12.3 % */
  pct: (v?: number | null, digits = 1) => (nil(v) ? '—' : `${(v * 100).toFixed(digits)} %`),
  /** 0.1234 → +12.3 % */
  signedPct: (v?: number | null, digits = 1) => (nil(v) ? '—' : `${v > 0 ? '+' : ''}${(v * 100).toFixed(digits)} %`),
  signedUsd: (v?: number | null) => (nil(v) ? '—' : `${v > 0 ? '+' : ''}${usd0.format(v)}`),
  date: (iso: string) => new Date(iso).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' }),
  month: (iso: string) => new Date(iso.length === 7 ? `${iso}-01` : iso).toLocaleDateString('en-US', { month: 'short', year: '2-digit' }),
}

export const signClass = (v?: number | null) => (v === null || v === undefined || v === 0 ? '' : v > 0 ? 'text-positive' : 'text-negative')
