import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '../auth'

const user = { id: '1', email: 'ana@example.com', fullName: 'Ana Lee', role: 'CUSTOMER' }
const inOneHour = () => new Date(Date.now() + 3_600_000).toISOString()

function respond(status: number, body: unknown) {
  return vi
    .fn<(url: string, init?: RequestInit) => Promise<unknown>>()
    .mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body) })
}

describe('auth store', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('logging in keeps the user, but never the token', async () => {
    vi.stubGlobal('fetch', respond(200, { token: 'jwt-1', expiresAt: inOneHour(), user }))
    const auth = useAuthStore()

    await auth.login('ana@example.com', 's3cret-pass')

    expect(auth.isLoggedIn).toBe(true)
    expect(auth.user?.fullName).toBe('Ana Lee')
    // The token lives only in the HttpOnly cookie the server set
    expect(JSON.stringify({ ...localStorage })).not.toContain('jwt-1')
  })

  it('a failed login keeps the user signed out and shows the server message', async () => {
    vi.stubGlobal('fetch', respond(401, { detail: 'Invalid email or password' }))
    const auth = useAuthStore()

    await expect(auth.login('ana@example.com', 'wrong')).rejects.toThrow(
      'Invalid email or password',
    )
    expect(auth.isLoggedIn).toBe(false)
  })

  it('after a reload, the user comes from the server through the cookie', async () => {
    localStorage.setItem('claimdesk.signedInUntil', inOneHour())
    const fetch = respond(200, user)
    vi.stubGlobal('fetch', fetch)
    const auth = useAuthStore()

    await auth.loadUser()

    expect(fetch).toHaveBeenCalledWith('/api/auth/me', expect.anything())
    expect(auth.user?.fullName).toBe('Ana Lee')
  })

  it('without a sign-in, a reload asks the server nothing', async () => {
    localStorage.setItem('claimdesk.signedInUntil', '2000-01-01T00:00:00Z')
    const fetch = respond(200, user)
    vi.stubGlobal('fetch', fetch)

    await useAuthStore().loadUser()

    expect(fetch).not.toHaveBeenCalled()
  })

  it('a cookie the server rejects ends the session', async () => {
    localStorage.setItem('claimdesk.signedInUntil', inOneHour())
    vi.stubGlobal('fetch', respond(401, {}))
    const auth = useAuthStore()

    await auth.loadUser()

    expect(auth.isLoggedIn).toBe(false)
    expect(localStorage.getItem('claimdesk.signedInUntil')).toBeNull()
  })

  it('logging out asks the server to delete the cookie', async () => {
    const fetch = respond(200, { token: 'jwt-1', expiresAt: inOneHour(), user })
    vi.stubGlobal('fetch', fetch)
    const auth = useAuthStore()
    await auth.login('ana@example.com', 's3cret-pass')

    auth.logout()

    expect(auth.isLoggedIn).toBe(false)
    expect(fetch).toHaveBeenLastCalledWith(
      '/api/auth/logout',
      expect.objectContaining({ method: 'POST' }),
    )
  })

  it('removes a token stored by earlier versions', () => {
    localStorage.setItem('claimdesk.session', JSON.stringify({ token: 'old-jwt' }))

    useAuthStore()

    expect(localStorage.getItem('claimdesk.session')).toBeNull()
  })

  it('sends the CSRF header the API requires with the cookie', async () => {
    const fetch = respond(200, { token: 'jwt-1', expiresAt: inOneHour(), user })
    vi.stubGlobal('fetch', fetch)

    await useAuthStore().login('ana@example.com', 's3cret-pass')

    const init = fetch.mock.calls[0]![1]!
    expect(init.headers).toMatchObject({ 'X-Requested-With': 'XMLHttpRequest' })
  })
})
