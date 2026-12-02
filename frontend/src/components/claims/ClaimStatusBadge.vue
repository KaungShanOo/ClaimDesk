<template>
  <span
    class="inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold"
    :class="classes[status]"
  >
    {{ CLAIM_STATUSES[status] }}
  </span>
</template>

<script setup lang="ts">
import { CLAIM_STATUSES, type ClaimStatus } from '@/api/claims'

defineProps<{ status: ClaimStatus }>()

const classes: Record<ClaimStatus, string> = {
  SUBMITTED: 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300',
  IN_REVIEW: 'bg-amber-100 dark:bg-amber-900/40 text-amber-800 dark:text-amber-300',
  APPROVED: 'bg-emerald-100 dark:bg-emerald-900/40 text-emerald-800 dark:text-emerald-300',
  REJECTED: 'bg-red-100 dark:bg-red-900/40 text-red-800 dark:text-red-300',
}
</script>
