<template>
  <ol class="relative ml-2 border-l border-slate-200 dark:border-slate-700">
    <li v-for="event in history" :key="event.id" class="mb-6 ml-6 last:mb-0">
      <span
        class="absolute -left-1.5 mt-1.5 h-3 w-3 rounded-full border-2 border-white dark:border-slate-900"
        :class="event.kind === 'STATUS_CHANGED' ? dot[event.toStatus] : 'bg-sky-500'"
      ></span>
      <p class="text-sm font-medium text-slate-900 dark:text-slate-100">{{ describe(event) }}</p>
      <p class="text-xs text-slate-500 dark:text-slate-400">
        {{ event.actor.fullName }} ·
        {{ event.actor.role === 'ADJUSTER' ? 'Adjuster' : 'Customer' }} ·
        {{ formatDateTime(event.at) }}
      </p>
      <p
        v-if="event.note"
        class="mt-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-sm whitespace-pre-line text-slate-700 dark:text-slate-300"
      >
        {{ event.note }}
      </p>
    </li>
  </ol>
</template>

<script setup lang="ts">
import type { ClaimEvent, ClaimStatus } from '@/api/claims'
import { formatDateTime } from '@/utils/format'

defineProps<{ history: ClaimEvent[] }>()

const dot: Record<ClaimStatus, string> = {
  SUBMITTED: 'bg-slate-400',
  IN_REVIEW: 'bg-amber-500',
  APPROVED: 'bg-emerald-500',
  REJECTED: 'bg-red-500',
}

const verbs: Record<ClaimStatus, string> = {
  SUBMITTED: 'Claim submitted',
  IN_REVIEW: 'Review started',
  APPROVED: 'Claim approved',
  REJECTED: 'Claim rejected',
}

const describe = (event: ClaimEvent) => {
  switch (event.kind) {
    case 'TAKEN_OVER': // only adjusters see these
      return 'Review taken over'
    case 'EDITED':
      return 'Claim details edited'
    case 'DOCUMENT_ADDED':
      return 'Document added'
    case 'DOCUMENT_REMOVED':
      return 'Document removed'
    default:
      return verbs[event.toStatus]
  }
}
</script>
