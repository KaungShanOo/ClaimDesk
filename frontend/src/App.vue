<template>
  <div class="min-h-screen bg-slate-50 text-slate-900">
    <header class="border-b border-slate-200 bg-white">
      <div class="mx-auto flex h-16 max-w-5xl items-center justify-between px-4">
        <RouterLink to="/" class="text-xl font-bold"
          >Claim<span class="text-sky-600">Desk</span></RouterLink
        >
        <nav class="flex items-center gap-4 text-sm font-medium">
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
              to="/register"
              class="rounded-lg bg-sky-600 px-3 py-1.5 text-white hover:bg-sky-700"
            >
              Sign up
            </RouterLink>
          </template>
        </nav>
      </div>
    </header>
    <main class="mx-auto max-w-5xl px-4 py-12">
      <RouterView />
    </main>
  </div>
</template>

<script setup lang="ts">
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

async function logout() {
  auth.logout()
  await router.push('/login')
}
</script>
