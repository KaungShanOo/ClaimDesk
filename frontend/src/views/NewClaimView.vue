<template>
  <div class="mx-auto max-w-xl">
    <RouterLink to="/dashboard" class="text-sm text-sky-600 hover:underline"
      >← Back to my claims</RouterLink
    >
    <h1 class="mt-2 text-2xl font-bold">New claim</h1>
    <p class="mt-2 text-sm text-slate-600">
      Tell us what happened. An adjuster will review your claim.
    </p>

    <form class="mt-6 space-y-5" novalidate @submit.prevent="submit">
      <label class="block">
        <span class="text-sm font-medium text-slate-700">Type of claim</span>
        <select
          v-model="form.type"
          data-test="type"
          class="mt-1 block w-full rounded-lg border px-3 py-2"
          :class="fieldErrors.type ? 'border-red-400' : 'border-slate-300'"
        >
          <option value="" disabled>Choose a type</option>
          <option v-for="(label, value) in CLAIM_TYPES" :key="value" :value="value">
            {{ label }}
          </option>
        </select>
        <span v-if="fieldErrors.type" class="mt-1 block text-sm text-red-600">{{
          fieldErrors.type
        }}</span>
      </label>

      <div class="grid gap-5 sm:grid-cols-2">
        <TextField
          v-model="form.incidentDate"
          label="Date of incident"
          type="date"
          :max="today"
          :error="fieldErrors.incidentDate"
        />
        <TextField
          v-model="form.amountClaimed"
          label="Amount claimed (USD)"
          type="number"
          min="0.01"
          step="0.01"
          :error="fieldErrors.amountClaimed"
        />
      </div>

      <label class="block">
        <span class="text-sm font-medium text-slate-700">What happened?</span>
        <textarea
          v-model="form.description"
          data-test="description"
          rows="5"
          maxlength="2000"
          class="mt-1 block w-full rounded-lg border px-3 py-2"
          :class="fieldErrors.description ? 'border-red-400' : 'border-slate-300'"
        ></textarea>
        <span class="mt-1 flex justify-between text-sm">
          <span class="text-red-600">{{ fieldErrors.description }}</span>
          <span class="text-slate-500">{{ form.description.length }} / 2000</span>
        </span>
      </label>

      <p v-if="error" class="text-sm text-red-600" role="alert" data-test="form-error">
        {{ error }}
      </p>
      <button
        type="submit"
        :disabled="busy"
        class="w-full rounded-lg bg-sky-600 px-4 py-2 font-semibold text-white hover:bg-sky-700 disabled:opacity-60"
      >
        {{ busy ? 'Submitting…' : 'Submit claim' }}
      </button>
    </form>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import TextField from '@/components/TextField.vue'
import { CLAIM_TYPES, createClaim, type NewClaim } from '@/api/claims'
import { ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { todayIso } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const today = todayIso()

const form = reactive<NewClaim>({ type: '', incidentDate: '', amountClaimed: '', description: '' })
const fieldErrors = ref<Record<string, string>>({})
const error = ref('')
const busy = ref(false)

async function submit() {
  error.value = ''
  fieldErrors.value = {}
  busy.value = true
  try {
    const claim = await createClaim(auth.token, form)
    await router.push(`/claims/${claim.id}`)
  } catch (e) {
    if (e instanceof ApiError) {
      fieldErrors.value = e.fieldErrors
      if (Object.keys(e.fieldErrors).length === 0) error.value = e.message
    } else {
      error.value = 'Something went wrong. Please try again.'
    }
  } finally {
    busy.value = false
  }
}
</script>
