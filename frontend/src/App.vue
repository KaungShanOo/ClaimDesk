<template>
  <div class="min-h-screen bg-slate-50 text-slate-900">
    <header class="border-b border-slate-200 bg-white">
      <div class="mx-auto flex h-16 max-w-5xl items-center justify-between px-4">
        <RouterLink to="/" class="text-xl font-bold"
          >Claim<span class="text-sky-600">Desk</span></RouterLink
        >
        <nav class="flex items-center gap-4 text-sm font-medium">
          <!-- A static page served from public/docs, outside the Vue app -->
          <a href="/docs/index.html" class="text-slate-600 hover:text-sky-600">API docs</a>
          <template v-if="auth.isLoggedIn">
            <RouterLink to="/dashboard" class="hover:text-sky-600">Dashboard</RouterLink>
            <span v-if="auth.user" class="text-slate-500">{{ auth.user.fullName }}</span>
            <button type="button" class="text-slate-600 hover:text-sky-600" @click="logout">
              Log out
            </button>
          </template>
          <template v-else>
            <RouterLink to="/login" class="hover:text-sky-600">Log in</RouterLink>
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
          ? 'border-amber-200 bg-amber-50 text-amber-900'
          : 'border-red-200 bg-red-50 text-red-800'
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
import { DEMO_MODE } from '@/config'

const auth = useAuthStore()
const router = useRouter()
const { status, wakeServer } = useServer()

// Start waking the backend as soon as anyone opens the app
onMounted(() => wakeServer())

async function logout() {
  auth.logout()
  await router.push('/login')
}
</script>
