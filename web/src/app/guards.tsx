import { useEffect } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import { env } from '@/env'
import { useSignedIn } from './session'

/** Signed-out visitors: in production / shows the landing page; everywhere else (and any other page) goes to /login and remembers where they were going. */
export function RequireAuth() {
  const location = useLocation()
  const { loaded, signedIn } = useSignedIn()
  // Production only: on localhost / goes straight to sign-in so the app is reachable while developing.
  const toLanding = import.meta.env.PROD && loaded && !signedIn && location.pathname === '/'
  useEffect(() => { if (toLanding) window.location.replace(env.VITE_LANDING_URL) }, [toLanding])
  if (!loaded || toLanding) return null
  if (!signedIn) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  return <Outlet />
}
