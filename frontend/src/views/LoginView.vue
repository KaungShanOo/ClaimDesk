<template>
  <div class="mx-auto max-w-sm">
    <h1 class="text-2xl font-bold">Log in</h1>
    <form class="mt-6 space-y-4" @submit.prevent="submit(email, password)">
      <TextField v-model="email" label="Email" type="email" autocomplete="email" />
      <TextField
        v-model="password"
        label="Password"
        type="password"
        autocomplete="current-password"
      />
      <p
        v-if="error"
        class="text-sm text-red-600 dark:text-red-400"
        role="alert"
        data-test="form-error"
      >
        {{ error }}
      </p>
      <button
        type="submit"
        :disabled="busy"
        class="w-full rounded-lg bg-sky-600 px-4 py-2 font-semibold text-white hover:bg-sky-700 disabled:opacity-60"
      >
        {{ busy ? 'Logging in…' : 'Log in' }}
      </button>
    </form>

    <div
      v-if="demoPassword"
      class="mt-8 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 p-4"
    >
      <p class="text-sm font-medium text-slate-700 dark:text-slate-300">
        {{
          status === 'ready'
            ? 'Just looking around? Try a demo account:'
            : 'Demo accounts are ready once the server wakes up…'
        }}
      </p>
      <div class="mt-3 grid grid-cols-3 gap-3">
        <button
          type="button"
          :disabled="status !== 'ready' || busy"
          class="flex-1 rounded-lg border border-slate-300 dark:border-slate-600 px-3 py-2 text-sm font-medium hover:border-sky-500 disabled:opacity-50"
          @click="submit('customer@demo.claimdesk.dev', demoPassword)"
        >
          Customer
        </button>
        <button
          type="button"
          :disabled="status !== 'ready' || busy"
          class="flex-1 rounded-lg border border-slate-300 dark:border-slate-600 px-3 py-2 text-sm font-medium hover:border-sky-500 disabled:opacity-50"
          @click="submit('adjuster@demo.claimdesk.dev', demoPassword)"
        >
          Adjuster
        </button>
        <button
          type="button"
          :disabled="status !== 'ready' || busy"
          class="flex-1 rounded-lg border border-slate-300 dark:border-slate-600 px-3 py-2 text-sm font-medium hover:border-sky-500 disabled:opacity-50"
          @click="submit('adjuster2@demo.claimdesk.dev', demoPassword)"
        >
          Adjuster 2
        </button>
      </div>
    </div>

    <p v-if="!DEMO_MODE" class="mt-6 text-sm text-slate-600 dark:text-slate-400">
      No account yet?
      <RouterLink to="/register" class="font-medium text-sky-600 dark:text-sky-400 hover:underline"
        >Sign up</RouterLink
      >
    </p>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import TextField from '@/components/TextField.vue'
import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/api/http'
import { useServer } from '@/composables/useServer'
import { DEMO_MODE, DEMO_PASSWORD } from '@/config'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const demoPassword = DEMO_PASSWORD
const { status } = useServer()

const email = ref('')
const password = ref('')
const error = ref('')
const busy = ref(false)

async function submit(loginEmail: string, loginPassword: string) {
  error.value = ''
  busy.value = true
  try {
    await auth.login(loginEmail, loginPassword)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    // Only follow in-app paths, never another site
    await router.push(
      redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/dashboard',
    )
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Something went wrong. Please try again.'
  } finally {
    busy.value = false
  }
}
</script>
