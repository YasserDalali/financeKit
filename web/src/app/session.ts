import { useAuth, useClerk } from '@clerk/react'
import { useNavigate } from 'react-router'
import { $api, queryClient } from '@/api/query'
import { useClerkAuth } from '@/auth/mode'
import { tokenStore } from '@/auth/token'

/** Signed-in state: Clerk's session, or the local token. Chosen once at module load, so hook order never changes. */
export const useSignedIn: () => { loaded: boolean; signedIn: boolean } = useClerkAuth
  ? () => { const a = useAuth(); return { loaded: a.isLoaded, signedIn: !!a.isSignedIn } }
  : () => ({ loaded: true, signedIn: tokenStore.get() !== null })

export function useMe() {
  const { signedIn } = useSignedIn()
  return $api.useQuery('get', '/api/v1/me', {}, { enabled: signedIn })
}

export const useSignOut: () => () => void = useClerkAuth
  ? () => { const clerk = useClerk(); return () => { queryClient.clear(); void clerk.signOut({ redirectUrl: '/login' }) } }
  : () => {
      const navigate = useNavigate()
      return () => { tokenStore.clear(); queryClient.clear(); navigate('/login', { replace: true }) }
    }
