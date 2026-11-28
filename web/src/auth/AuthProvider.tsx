import type { ReactNode } from 'react'
import { ClerkProvider } from '@clerk/react'
import { router } from '@/routes'
import { AuthBridge } from './AuthBridge'
import { CLERK_KEY } from './mode'

/** Wraps the app in Clerk when it is configured; otherwise passes children through (local login). */
export function AuthProvider({ children }: { children: ReactNode }) {
  if (!CLERK_KEY) return <>{children}</>
  return (
    <ClerkProvider publishableKey={CLERK_KEY} signInUrl="/login" signUpUrl="/register" signInFallbackRedirectUrl="/" signUpFallbackRedirectUrl="/"
      routerPush={(to) => router.navigate(to)} routerReplace={(to) => router.navigate(to, { replace: true })}
      appearance={{ variables: { colorPrimary: '#0014dc', colorForeground: '#0a0b1f', colorMutedForeground: '#5b6270', borderRadius: '0.375rem', fontFamily: 'Phonic, "Hanken Grotesk Variable", system-ui, sans-serif' } }}>
      <AuthBridge>{children}</AuthBridge>
    </ClerkProvider>
  )
}
