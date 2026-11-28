import createClient, { type Middleware } from 'openapi-fetch'
import { getBearerToken } from '@/auth/token'
import { env } from '@/env'
import type { paths } from './schema'

export { tokenStore } from '@/auth/token'

const auth: Middleware = {
  async onRequest({ request }) {
    const token = await getBearerToken()
    if (token) request.headers.set('Authorization', `Bearer ${token}`)
    return request
  },
}

/**
 * Placeholder mode: requests are answered in-process by the MSW handlers (no service worker needed),
 * and anything without a handler falls through to the real network. Loaded lazily, so it is not
 * part of the bundle's main chunk when VITE_USE_MOCKS=false.
 */
const mockFetch = async (request: Request) => {
  const [{ getResponse }, { handlers }] = await Promise.all([import('msw'), import('@/mocks/handlers')])
  return (await getResponse(handlers, request)) ?? fetch(request)
}

/** Typed client: every path, parameter and body is checked against docs/openapi/finrisk.yaml. */
export const client = createClient<paths>({
  baseUrl: env.VITE_API_BASE_URL,
  fetch: env.VITE_USE_MOCKS ? mockFetch : undefined,
})
client.use(auth)
