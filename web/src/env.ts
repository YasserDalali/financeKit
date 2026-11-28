import { z } from 'zod'

const Env = z.object({
  VITE_API_BASE_URL: z.url().default('http://localhost:8080'),
  // Optional. When set, sign-in goes through Clerk; when empty, the local email/password login is used.
  VITE_CLERK_PUBLISHABLE_KEY: z.string().optional(),
  // Public marketing site; signed-out visitors who open / are sent here.
  VITE_LANDING_URL: z.url().default('https://finance-kit-bay.vercel.app'),
  // "false" (default) calls the real backend. "true" serves placeholder data from MSW for every endpoint.
  VITE_USE_MOCKS: z.enum(['true', 'false']).default('false').transform((v) => v === 'true'),
})

export const env = Env.parse(import.meta.env)
