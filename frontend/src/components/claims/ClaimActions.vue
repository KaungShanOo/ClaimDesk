<template>
  <section
    class="rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 p-6"
  >
    <h2 class="font-semibold">Review</h2>

    <div v-if="canStartReview" class="mt-3">
      <p class="text-sm text-slate-600 dark:text-slate-400">
        Start the review to approve or reject this claim.
      </p>
      <button
        type="button"
        data-test="start-review"
        :disabled="busy"
        class="mt-4 rounded-lg bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-700 disabled:opacity-60"
        @click="send('IN_REVIEW')"
      >
        Start review
      </button>
    </div>

    <form v-else-if="canDecide" class="mt-3" @submit.prevent>
      <label class="block">
        <span class="text-sm font-medium text-slate-700 dark:text-slate-300"
          >Note to the customer</span
        >
        <span class="text-sm text-slate-500 dark:text-slate-400"> (required to reject)</span>
        <textarea
          v-model="note"
          data-test="note"
          rows="3"
          maxlength="1000"
          class="mt-1 block w-full rounded-lg border bg-white dark:bg-slate-900 px-3 py-2"
          :class="noteError ? 'border-red-400' : 'border-slate-300 dark:border-slate-600'"
        ></textarea>
        <span
          v-if="noteError"
          class="mt-1 block text-sm text-red-600 dark:text-red-400"
          data-test="note-error"
          >{{ noteError }}</span
        >
      </label>
      <div class="mt-4 flex gap-3">
        <button
          type="button"
          data-test="approve"
          :disabled="busy"
          class="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
          @click="send('APPROVED')"
        >
          Approve
        </button>
        <button
          type="button"
          data-test="reject"
          :disabled="busy"
          class="rounded-lg bg-red-600 px-4 py-2 text-sm font-semibold text-white hover:bg-red-700 disabled:opacity-60"
          @click="send('REJECTED')"
        >
          Reject
        </button>
      </div>
    </form>

    <div v-else-if="claim.canTakeOver" class="mt-3">
      <p class="text-sm text-slate-600 dark:text-slate-400" data-test="reviewed-by">
        {{ claim.reviewer?.fullName ?? 'Another adjuster' }} is reviewing this claim. To approve or
        reject it yourself, for example while they're away, take the review over. It's recorded in
        the claim's history.
      </p>
      <button
        type="button"
        data-test="take-over"
        :disabled="busy"
        class="mt-4 rounded-lg border border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 px-4 py-2 text-sm font-semibold text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-60"
        @click="takeOver"
      >
        Take over review
      </button>
    </div>

    <p
      v-if="error"
      class="mt-4 text-sm text-red-600 dark:text-red-400"
      role="alert"
      data-test="action-error"
    >
      {{ error }}
    </p>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { moveClaim, takeOverClaim, type ClaimDetail, type ClaimStatus } from '@/api/claims'
import { ApiError } from '@/api/http'

const props = defineProps<{ claim: ClaimDetail }>()
const emit = defineEmits<{ updated: [claim: ClaimDetail] }>()

const note = ref('')
const noteError = ref('')
const error = ref('')
const busy = ref(false)

// The server says which moves are allowed; the UI only offers those
const canStartReview = computed(() => props.claim.nextStatuses.includes('IN_REVIEW'))
const canDecide = computed(
  () =>
    props.claim.nextStatuses.includes('APPROVED') || props.claim.nextStatuses.includes('REJECTED'),
)

async function send(status: ClaimStatus) {
  error.value = ''
  noteError.value = ''
  if (status === 'REJECTED' && !note.value.trim()) {
    noteError.value = 'Give the customer a reason for the rejection.'
    return
  }
  busy.value = true
  try {
    const updated = await moveClaim(props.claim.id, status, note.value)
    note.value = ''
    emit('updated', updated)
  } catch (e) {
    if (e instanceof ApiError) {
      noteError.value = e.fieldErrors.note ?? ''
      if (!noteError.value) error.value = e.message
    } else {
      error.value = 'Something went wrong. Please try again.'
    }
  } finally {
    busy.value = false
  }
}

async function takeOver() {
  error.value = ''
  busy.value = true
  try {
    emit('updated', await takeOverClaim(props.claim.id))
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Something went wrong. Please try again.'
  } finally {
    busy.value = false
  }
}
</script>
