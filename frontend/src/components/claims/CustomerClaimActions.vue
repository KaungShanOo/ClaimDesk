<template>
  <section
    class="rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 p-6"
  >
    <h2 class="font-semibold">Need to change something?</h2>
    <p class="mt-1 text-sm text-slate-600 dark:text-slate-400">
      You can edit or delete this claim until an adjuster starts reviewing it.
    </p>

    <div v-if="!confirming" class="mt-4 flex gap-3">
      <RouterLink
        :to="`/claims/${claim.id}/edit`"
        data-test="edit"
        class="rounded-lg bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-700"
      >
        Edit claim
      </RouterLink>
      <button
        type="button"
        data-test="delete"
        class="rounded-lg border border-slate-300 dark:border-slate-600 px-4 py-2 text-sm font-semibold text-red-600 dark:text-red-400 hover:border-red-500"
        @click="confirming = true"
      >
        Delete claim
      </button>
    </div>

    <div
      v-else
      class="mt-4 rounded-lg border border-red-200 dark:border-red-900 bg-red-50 dark:bg-red-950/40 p-4"
      role="alertdialog"
      aria-labelledby="delete-claim-title"
    >
      <p id="delete-claim-title" class="text-sm font-medium text-red-800 dark:text-red-300">
        Delete {{ claim.reference }} and its documents? This can't be undone.
      </p>
      <div class="mt-3 flex gap-3">
        <button
          type="button"
          data-test="confirm-delete"
          :disabled="busy"
          class="rounded-lg bg-red-600 px-4 py-2 text-sm font-semibold text-white hover:bg-red-700 disabled:opacity-60"
          @click="remove"
        >
          {{ busy ? 'Deleting…' : 'Delete for good' }}
        </button>
        <button
          type="button"
          :disabled="busy"
          class="rounded-lg border border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 px-4 py-2 text-sm font-semibold hover:border-sky-500"
          @click="confirming = false"
        >
          Keep it
        </button>
      </div>
    </div>

    <p
      v-if="error"
      class="mt-3 text-sm text-red-600 dark:text-red-400"
      role="alert"
      data-test="delete-error"
    >
      {{ error }}
    </p>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { deleteClaim, type ClaimDetail } from '@/api/claims'
import { ApiError } from '@/api/http'

const props = defineProps<{ claim: ClaimDetail }>()
const router = useRouter()

const confirming = ref(false)
const busy = ref(false)
const error = ref('')

async function remove() {
  busy.value = true
  error.value = ''
  try {
    await deleteClaim(props.claim.id)
    await router.push('/dashboard')
  } catch (e) {
    // Most likely an adjuster started the review meanwhile; the server says so
    error.value = e instanceof ApiError ? e.message : 'Could not delete this claim.'
    confirming.value = false
  } finally {
    busy.value = false
  }
}
</script>
