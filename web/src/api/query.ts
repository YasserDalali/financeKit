import createQueryClient from 'openapi-react-query'
import { QueryClient } from '@tanstack/react-query'
import { client } from './client'

/** Typed React Query hooks: $api.useQuery('get', '/api/v1/accounts'). */
export const $api = createQueryClient(client)

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 60_000,
      refetchOnWindowFocus: false,
      // Retry once on network failures only. An API error body (404, 503 DATA_UNAVAILABLE, ...) is a deliberate answer: retrying just doubles the wait.
      retry: (count, error) => count < 1 && !(error && typeof error === 'object' && 'code' in error),
    },
  },
})
