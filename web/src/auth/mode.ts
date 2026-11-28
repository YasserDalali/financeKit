/** Clerk when a publishable key is set, otherwise the local JWT login. Constant for the life of the page, so hooks may branch on it at module level. */
export const CLERK_KEY: string | undefined = import.meta.env.VITE_CLERK_PUBLISHABLE_KEY || undefined
export const useClerkAuth = CLERK_KEY !== undefined
