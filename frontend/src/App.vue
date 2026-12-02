<template>
  <div class="min-h-screen bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100">
    <header class="border-b border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900">
      <div class="mx-auto flex h-16 max-w-5xl items-center justify-between px-4">
        <RouterLink to="/" class="text-xl font-bold"
          >Claim<span class="text-sky-600 dark:text-sky-400">Desk</span></RouterLink
        >
        <nav class="flex items-center gap-4 text-sm font-medium">
          <button
            type="button"
            data-test="theme-toggle"
            class="rounded-lg p-1.5 text-slate-600 hover:bg-slate-100 hover:text-sky-600 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-sky-400"
            :aria-label="theme === 'dark' ? 'Switch to day mode' : 'Switch to night mode'"
            :title="theme === 'dark' ? 'Day mode' : 'Night mode'"
            @click="toggle"
          >
            <!-- Shows what a click switches to: the sun at night, the moon by day -->
            <svg
              v-if="theme === 'dark'"
              class="h-5 w-5"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              aria-hidden="true"
            >
              <circle cx="12" cy="12" r="4" />
              <path
                d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41"
              />
            </svg>
            <svg
              v-else
              class="h-5 w-5"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" />
            </svg>
          </button>
          <!-- A static page served from public/docs, outside the Vue app. Linked only on the public demo, for
               people looking at the project; customers and adjusters of a real deployment have no use for it.
               The page stays reachable at its URL, and the API checks every request whatever the docs say. -->
          <a
            v-if="DEMO_MODE"
            href="/docs/index.html"
            class="text-slate-600 dark:text-slate-400 hover:text-sky-600 dark:hover:text-sky-400"
            >API docs</a
          >
          <template v-if="auth.isLoggedIn">
            <RouterLink to="/dashboard" class="hover:text-sky-600 dark:hover:text-sky-400"
              >Dashboard</RouterLink
            >
            <span v-if="auth.user" class="text-slate-500 dark:text-slate-400">{{
              auth.user.fullName
            }}</span>
            <button
              type="button"
              class="text-slate-600 dark:text-slate-400 hover:text-sky-600 dark:hover:text-sky-400"
              @click="logout"
            >
              Log out
            </button>
          </template>
          <template v-else>
            <RouterLink to="/login" class="hover:text-sky-600 dark:hover:text-sky-400"
              >Log in</RouterLink
            >
            <RouterLink
              v-if="!DEMO_MODE"
              to="/register"
              class="rounded-lg bg-sky-600 px-3 py-1.5 text-white hover:bg-sky-700"
            >
              Sign up
            </RouterLink>
          </template>
        </nav>
      </div>
    </header>
    <div
      v-if="status === 'waking' || status === 'down'"
      class="border-b px-4 py-2.5 text-center text-sm"
      :class="
        status === 'waking'
          ? 'border-amber-200 dark:border-amber-900 bg-amber-50 dark:bg-amber-950/40 text-amber-900 dark:text-amber-200'
          : 'border-red-200 dark:border-red-900 bg-red-50 dark:bg-red-950/40 text-red-800 dark:text-red-300'
      "
      role="status"
    >
      <template v-if="status === 'waking'">
        Waking up the demo server… It runs on free hosting that sleeps when idle, so the first visit
        can take up to 3 minutes.
      </template>
      <template v-else
        >The demo server isn't responding right now. Please try again in a few minutes.</template
      >
    </div>
    <main class="mx-auto max-w-5xl px-4 py-12">
      <RouterView />
    </main>
  </div>
</template>

<script setup lang="ts">
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { onMounted } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useServer } from '@/composables/useServer'
import { useTheme } from '@/composables/useTheme'
import { DEMO_MODE } from '@/config'

const auth = useAuthStore()
const router = useRouter()
const { status, wakeServer } = useServer()
const { theme, toggle } = useTheme()

// Start waking the backend as soon as anyone opens the app
onMounted(() => wakeServer())

async function logout() {
  auth.logout()
  await router.push('/login')
}
</script>
