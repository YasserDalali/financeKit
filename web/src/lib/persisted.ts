import { useState } from 'react'

/** useState that survives reloads (per-browser UI preferences only). */
export function usePersisted<T>(key: string, initial: T) {
  const [v, setV] = useState<T>(() => {
    try { const s = localStorage.getItem(key); return s ? (JSON.parse(s) as T) : initial } catch { return initial }
  })
  const set = (next: T) => { setV(next); try { localStorage.setItem(key, JSON.stringify(next)) } catch { /* ignore */ } }
  return [v, set] as const
}
