/** Deterministic placeholder generators: same output on every load, so screens do not flicker. */
export function seeded(seed: number) {
  let s = seed >>> 0
  return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 2 ** 32)
}

export function hashSymbol(symbol: string) {
  return [...symbol].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7)
}

/** Random-walk daily closes ending today, business days only. */
export function priceWalk(symbol: string, days = 260, start = 100) {
  const rnd = seeded(hashSymbol(symbol))
  const out: { date: string; close: number }[] = []
  const d = new Date()
  let price = start * (0.5 + rnd())
  while (out.length < days) {
    if (d.getDay() !== 0 && d.getDay() !== 6) {
      out.push({ date: d.toISOString().slice(0, 10), close: Math.round(price * 100) / 100 })
      price *= 1 + (rnd() - 0.49) * 0.03
    }
    d.setDate(d.getDate() - 1)
  }
  return out.reverse()
}
