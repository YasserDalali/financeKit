/** Where "Try Demo" sends visitors: the web app's sign-in. Set VITE_APP_URL on the deployed landing site. */
export const APP_URL: string = (import.meta.env.VITE_APP_URL as string | undefined) || 'http://localhost:5173/login'
