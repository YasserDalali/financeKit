import { useEffect, useSyncExternalStore } from 'react'
import { $api } from '@/api/query'

/** The account the portfolio pages show. Remembered across visits in localStorage. */
const KEY = 'finrisk.account'
const listeners = new Set<() => void>()

const read = () => {
  try { const v = Number(localStorage.getItem(KEY)); return Number.isFinite(v) && v > 0 ? v : null } catch { return null }
}

export function setSelectedAccount(id: number) {
  try { localStorage.setItem(KEY, String(id)) } catch { /* private mode: keep in memory only */ }
  listeners.forEach((l) => l())
}

export function useSelectedAccount() {
  return useSyncExternalStore((l) => (listeners.add(l), () => listeners.delete(l)), read)
}

/**
 * The account every portfolio page shows: the remembered one if it still exists, otherwise the first account.
 * The choice is saved, so there is always exactly one selected account when the user has any.
 *
 * While the list is refetching, a remembered id missing from it may be a brand-new account the cached list does not
 * have yet. Then nothing is shown or saved until the fresh list arrives: falling back to the first account here would
 * point every account link (settings, delete) at the wrong account.
 */
export function useActiveAccount() {
  const selected = useSelectedAccount()
  const q = $api.useQuery('get', '/api/v1/accounts')
  const accounts = q.data?.content ?? []
  const remembered = accounts.find((a) => a.id === selected)
  const waiting = !remembered && selected !== null && q.isFetching
  const account = remembered ?? (waiting ? undefined : accounts[0])
  useEffect(() => { if (account && account.id !== selected) setSelectedAccount(account.id) }, [account, selected])
  return { account, accounts, isPending: q.isPending || waiting, isError: q.isError }
}
