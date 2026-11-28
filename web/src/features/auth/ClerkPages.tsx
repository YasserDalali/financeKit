import { SignIn, SignUp } from '@clerk/react'
import { AuthLayout } from './AuthLayout'

/** Clerk's hosted components in our shell. Path routing keeps Clerk's multi-step flows under /login/* and /register/*. */
export function ClerkSignIn() {
  return <AuthLayout title="Sign in" description="Your portfolios and the five lenses." bare><SignIn routing="path" path="/login" signUpUrl="/register" /></AuthLayout>
}
export function ClerkSignUp() {
  return <AuthLayout title="Create your account" description="Track your portfolios and test them against risk." bare><SignUp routing="path" path="/register" signInUrl="/login" /></AuthLayout>
}
