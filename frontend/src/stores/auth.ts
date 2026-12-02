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
  expiresAt: string
  user: User
}

// The login itself is an HttpOnly cookie that page scripts can't read. This only remembers until when the user is
// signed in, so a page reload knows whether asking the server for the user is worth it. It's not a secret.
const HINT_KEY = 'claimdesk.signedInUntil'
// Earlier versions kept the token itself in localStorage, where any script on the page could read it
const OLD_TOKEN_KEY = 'claimdesk.session'

function hintIsValid(): boolean {
  const until = localStorage.getItem(HINT_KEY)
  return until !== null && new Date(until) > new Date()
}

export const useAuthStore = defineStore('auth', () => {
  localStorage.removeItem(OLD_TOKEN_KEY)
  const user = ref<User | null>(null)

  const isLoggedIn = computed(() => user.value !== null)
  const isAdjuster = computed(() => user.value?.role === 'ADJUSTER')

  function start(res: AuthResponse) {
    user.value = res.user
    localStorage.setItem(HINT_KEY, res.expiresAt)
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

  function forget() {
    user.value = null
    localStorage.removeItem(HINT_KEY)
  }

  /** Signs out here at once, and asks the server to delete the cookie (best effort). */
  function logout() {
    forget()
    api('/auth/logout', { method: 'POST' }).catch(() => {})
  }

  /** Loads the signed-in user after a page reload; if the server no longer accepts the cookie, signs out. */
  async function loadUser() {
    if (user.value || !hintIsValid()) return
    try {
      user.value = await api<User>('/auth/me')
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) forget()
      else throw e
    }
  }

  return { user, isLoggedIn, isAdjuster, login, register, logout, loadUser }
})
