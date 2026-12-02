<template>
  <div v-if="summary" class="grid gap-3 sm:grid-cols-2" data-test="queue-summary">
    <button
      type="button"
      data-test="tile-submitted"
      class="rounded-lg border bg-white dark:bg-slate-900 p-4 text-left hover:border-sky-500"
      :class="
        active === 'SUBMITTED'
          ? 'border-sky-500 ring-1 ring-sky-500'
          : 'border-slate-200 dark:border-slate-700'
      "
      :aria-pressed="active === 'SUBMITTED'"
      @click="emit('filter', 'SUBMITTED')"
    >
      <span class="text-sm font-medium text-slate-600 dark:text-slate-400">New claims</span>
      <span class="mt-1 block text-3xl font-bold tabular-nums">{{ summary.submitted }}</span>
      <span
        v-if="summary.waitingTooLong > 0"
        class="mt-2 inline-block rounded-full bg-amber-100 dark:bg-amber-900/40 px-2 py-0.5 text-xs font-medium text-amber-800 dark:text-amber-300"
        data-test="waiting-too-long"
      >
        {{ summary.waitingTooLong }} waiting more than {{ summary.waitingAlertDays }} days
      </span>
      <span v-else class="mt-2 block text-xs text-slate-500 dark:text-slate-400"
        >Waiting for an adjuster</span
      >
    </button>
    <button
      type="button"
      data-test="tile-in-review"
      class="rounded-lg border bg-white dark:bg-slate-900 p-4 text-left hover:border-sky-500"
      :class="
        active === 'IN_REVIEW'
          ? 'border-sky-500 ring-1 ring-sky-500'
          : 'border-slate-200 dark:border-slate-700'
      "
      :aria-pressed="active === 'IN_REVIEW'"
      @click="emit('filter', 'IN_REVIEW')"
    >
      <span class="text-sm font-medium text-slate-600 dark:text-slate-400">In review</span>
      <span class="mt-1 block text-3xl font-bold tabular-nums">{{ summary.inReview }}</span>
      <span class="mt-2 block text-xs text-slate-500 dark:text-slate-400"
        >Waiting for a decision</span
      >
    </button>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { getQueueSummary, type ClaimStatus, type QueueSummary } from '@/api/claims'

/**
 * `active` is the status the queue is filtered by, so its tile shows as selected.
 * Changing `refreshKey` loads the counts again, so they stay in step with the queue.
 */
const props = defineProps<{ active?: ClaimStatus; refreshKey?: number }>()
const emit = defineEmits<{ filter: [status: ClaimStatus] }>()

const summary = ref<QueueSummary | null>(null)

watch(
  () => props.refreshKey,
  async () => {
    try {
      summary.value = await getQueueSummary()
    } catch {
      // The counts are a shortcut; the queue below still works without them
    }
  },
  { immediate: true },
)
</script>
