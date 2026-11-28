import { useClerkAuth } from './mode'

const LOCAL_KEY = 'finrisk.token'

/** Local-login token store, used only when Clerk is not configured. */
export const tokenStore = {
  get: () => localStorage.getItem(LOCAL_KEY),
  set: (token: string) => localStorage.setItem(LOCAL_KEY, token),
  clear: () => localStorage.removeItem(LOCAL_KEY),
}

// Clerk's getToken is a hook result, so AuthBridge registers it here for the API client to call per request.
let clerkGetToken: (() => Promise<string | null>) | null = null
export const registerClerkToken = (fn: (() => Promise<string | null>) | null) => { clerkGetToken = fn }

/** A fresh bearer token for the next API call (Clerk refreshes session tokens itself), or null when signed out. */
export async function getBearerToken(): Promise<string | null> {
  if (useClerkAuth) return clerkGetToken ? clerkGetToken() : null
  return tokenStore.get()
}
