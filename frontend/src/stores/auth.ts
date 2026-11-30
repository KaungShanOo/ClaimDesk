import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { api, ApiError } from '@/api/http'

export type Role = 'CUSTOMER' | 'ADJUSTER'

export interface User {
  id: string
  email: string
  fullName: string
  role: Role
}

interface AuthResponse {
  token: string
  expiresAt: string
  user: User
}

interface StoredSession {
  token: string
  expiresAt: string
}

const STORAGE_KEY = 'claimdesk.session'

function loadSession(): StoredSession | null {
  try {
    const session = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as StoredSession | null
    return session && new Date(session.expiresAt) > new Date() ? session : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const session = ref<StoredSession | null>(loadSession())
  const user = ref<User | null>(null)

  const token = computed(() => session.value?.token ?? null)
  const isLoggedIn = computed(() => token.value !== null)
  const isAdjuster = computed(() => user.value?.role === 'ADJUSTER')

  function start(res: AuthResponse) {
    session.value = { token: res.token, expiresAt: res.expiresAt }
    user.value = res.user
    localStorage.setItem(STORAGE_KEY, JSON.stringify(session.value))
  }

  async function login(email: string, password: string) {
    start(await api<AuthResponse>('/auth/login', { method: 'POST', body: { email, password } }))
  }

  async function register(fullName: string, email: string, password: string) {
    start(
      await api<AuthResponse>('/auth/register', {
        method: 'POST',
        body: { fullName, email, password },
      }),
    )
  }

  function logout() {
    session.value = null
    user.value = null
    localStorage.removeItem(STORAGE_KEY)
  }

  /** Loads the signed-in user after a page reload; a rejected token ends the session. */
  async function loadUser() {
    if (!token.value || user.value) return
    try {
      user.value = await api<User>('/auth/me', { token: token.value })
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) logout()
      else throw e
    }
  }

  return { token, user, isLoggedIn, isAdjuster, login, register, logout, loadUser }
})
