// Build-time settings from .env files (see .env.development and .env.production)

/** The public demo: sign-up is hidden and visitors use the demo accounts. */
export const DEMO_MODE = import.meta.env.VITE_DEMO_MODE === 'true'

/** Password of the seeded demo accounts; when set, the login page shows one-click demo buttons. */
export const DEMO_PASSWORD = (import.meta.env.VITE_DEMO_PASSWORD as string | undefined) || undefined
