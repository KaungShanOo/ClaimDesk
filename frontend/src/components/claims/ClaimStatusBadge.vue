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
  SUBMITTED: 'bg-slate-100 text-slate-700',
  IN_REVIEW: 'bg-amber-100 text-amber-800',
  APPROVED: 'bg-emerald-100 text-emerald-800',
  REJECTED: 'bg-red-100 text-red-800',
}
</script>
