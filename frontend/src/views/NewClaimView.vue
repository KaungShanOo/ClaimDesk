<template>
  <div class="mx-auto max-w-xl">
    <RouterLink to="/dashboard" class="text-sm text-sky-600 dark:text-sky-400 hover:underline"
      >← Back to my claims</RouterLink
    >
    <h1 class="mt-2 text-2xl font-bold">New claim</h1>
    <p class="mt-2 text-sm text-slate-600 dark:text-slate-400">
      Tell us what happened. An adjuster will review your claim.
    </p>

    <ClaimForm class="mt-6" submit-label="Submit claim" busy-label="Submitting…" :save="submit" />
  </div>
</template>

<script setup lang="ts">
import { RouterLink, useRouter } from 'vue-router'
import ClaimForm from '@/components/claims/ClaimForm.vue'
import { createClaim, type NewClaim } from '@/api/claims'

const router = useRouter()

async function submit(form: NewClaim) {
  const claim = await createClaim(form)
  await router.push(`/claims/${claim.id}`)
}
</script>
