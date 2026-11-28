/** The API's error message (every error body has one), or a fallback for network failures. */
export const errorMessage = (e: unknown, fallback: string) => (e as { message?: string } | null)?.message ?? fallback
