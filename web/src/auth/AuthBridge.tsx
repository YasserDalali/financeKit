import { useEffect, type ReactNode } from 'react'
import { useAuth } from '@clerk/react'
import { queryClient } from '@/api/query'
import { registerClerkToken } from './token'

/** Inside ClerkProvider: hands Clerk's token getter to the API client and clears cached data when the user changes. */
export function AuthBridge({ children }: { children: ReactNode }) {
  const { getToken, userId, isLoaded } = useAuth()
  registerClerkToken(() => getToken())
  useEffect(() => { if (isLoaded) queryClient.clear() }, [userId, isLoaded])
  useEffect(() => () => registerClerkToken(null), [])
  return <>{children}</>
}
