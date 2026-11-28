import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { tokenStore } from '@/auth/token'
import { queryClient } from '@/api/query'
import type { Schema } from '@/api/types'

type Result = { data?: Schema<'TokenResponse'>; error?: Schema<'Error'> }

/** Stores the token from login/register, then returns to the page the user wanted. */
export function useAuthSubmit() {
  const navigate = useNavigate()
  const location = useLocation()
  const [error, setError] = useState<string | null>(null)

  const finish = ({ data, error }: Result) => {
    if (!data) return setError(error?.message ?? 'Something went wrong. Try again.')
    tokenStore.set(data.token)
    queryClient.clear()
    navigate((location.state as { from?: string } | null)?.from ?? '/', { replace: true })
  }
  return { error, finish }
}
