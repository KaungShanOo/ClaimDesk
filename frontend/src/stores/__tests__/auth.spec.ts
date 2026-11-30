import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '../auth'

const user = { id: '1', email: 'ana@example.com', fullName: 'Ana Lee', role: 'CUSTOMER' }
const inOneHour = () => new Date(Date.now() + 3_600_000).toISOString()

function respond(status: number, body: unknown) {
  return vi
    .fn<() => Promise<unknown>>()
    .mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body) })
}

describe('auth store', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('logging in stores the session and the user', async () => {
    vi.stubGlobal('fetch', respond(200, { token: 'jwt-1', expiresAt: inOneHour(), user }))
    const auth = useAuthStore()

    await auth.login('ana@example.com', 's3cret-pass')

    expect(auth.isLoggedIn).toBe(true)
    expect(auth.user?.fullName).toBe('Ana Lee')
    expect(JSON.parse(localStorage.getItem('claimdesk.session')!).token).toBe('jwt-1')
  })

  it('a failed login keeps the user signed out and shows the server message', async () => {
    vi.stubGlobal('fetch', respond(401, { detail: 'Invalid email or password' }))
    const auth = useAuthStore()

    await expect(auth.login('ana@example.com', 'wrong')).rejects.toThrow(
      'Invalid email or password',
    )
    expect(auth.isLoggedIn).toBe(false)
  })

  it('an expired stored session is ignored', () => {
    localStorage.setItem(
      'claimdesk.session',
      JSON.stringify({ token: 'old', expiresAt: '2000-01-01T00:00:00Z' }),
    )

    expect(useAuthStore().isLoggedIn).toBe(false)
  })

  it('a stored token the server rejects ends the session', async () => {
    localStorage.setItem(
      'claimdesk.session',
      JSON.stringify({ token: 'revoked', expiresAt: inOneHour() }),
    )
    vi.stubGlobal('fetch', respond(401, {}))
    const auth = useAuthStore()

    await auth.loadUser()

    expect(auth.isLoggedIn).toBe(false)
    expect(localStorage.getItem('claimdesk.session')).toBeNull()
  })
})
