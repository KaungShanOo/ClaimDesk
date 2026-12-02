<template>
  <div class="mx-auto max-w-sm">
    <h1 class="text-2xl font-bold">Create an account</h1>
    <p class="mt-2 text-sm text-slate-600 dark:text-slate-400">
      Sign up to submit and track your insurance claims.
    </p>
    <form class="mt-6 space-y-4" @submit.prevent="submit">
      <TextField
        v-model="fullName"
        label="Full name"
        autocomplete="name"
        :error="fieldErrors.fullName"
      />
      <TextField
        v-model="email"
        label="Email"
        type="email"
        autocomplete="email"
        :error="fieldErrors.email"
      />
      <TextField
        v-model="password"
        label="Password (at least 8 characters)"
        type="password"
        autocomplete="new-password"
        :error="fieldErrors.password"
      />
      <p v-if="error" class="text-sm text-red-600 dark:text-red-400" role="alert">{{ error }}</p>
      <button
        type="submit"
        :disabled="busy"
        class="w-full rounded-lg bg-sky-600 px-4 py-2 font-semibold text-white hover:bg-sky-700 disabled:opacity-60"
      >
        {{ busy ? 'Creating account…' : 'Sign up' }}
      </button>
    </form>
    <p class="mt-6 text-sm text-slate-600 dark:text-slate-400">
      Already have an account?
      <RouterLink to="/login" class="font-medium text-sky-600 dark:text-sky-400 hover:underline"
        >Log in</RouterLink
      >
    </p>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import TextField from '@/components/TextField.vue'
import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/api/http'

const auth = useAuthStore()
const router = useRouter()

const fullName = ref('')
const email = ref('')
const password = ref('')
const error = ref('')
const fieldErrors = ref<Record<string, string>>({})
const busy = ref(false)

async function submit() {
  error.value = ''
  fieldErrors.value = {}
  busy.value = true
  try {
    await auth.register(fullName.value, email.value, password.value)
    await router.push('/dashboard')
  } catch (e) {
    if (e instanceof ApiError) {
      fieldErrors.value = e.fieldErrors
      // Field problems show under each field; only show the summary when there are none
      if (Object.keys(e.fieldErrors).length === 0) error.value = e.message
    } else {
      error.value = 'Something went wrong. Please try again.'
    }
  } finally {
    busy.value = false
  }
}
</script>
