<template>
  <div class="overflow-x-auto rounded-lg border border-slate-200 bg-white">
    <table class="min-w-full text-sm">
      <thead
        class="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-500"
      >
        <tr>
          <th class="px-4 py-3">Claim</th>
          <th v-if="showCustomer" class="px-4 py-3">Customer</th>
          <th class="px-4 py-3">Type</th>
          <th class="px-4 py-3">Incident</th>
          <th class="px-4 py-3 text-right">Amount</th>
          <th class="px-4 py-3">Status</th>
          <th v-if="showReviewer" class="px-4 py-3">Reviewer</th>
        </tr>
      </thead>
      <tbody class="divide-y divide-slate-100">
        <tr v-for="claim in claims" :key="claim.id" class="hover:bg-slate-50">
          <td class="px-4 py-3 font-medium">
            <RouterLink :to="`/claims/${claim.id}`" class="text-sky-700 hover:underline">
              {{ claim.reference }}
            </RouterLink>
          </td>
          <td v-if="showCustomer" class="px-4 py-3">{{ claim.customer.fullName }}</td>
          <td class="px-4 py-3">{{ CLAIM_TYPES[claim.type] }}</td>
          <td class="px-4 py-3 whitespace-nowrap">{{ formatDate(claim.incidentDate) }}</td>
          <td class="px-4 py-3 text-right tabular-nums">{{ formatMoney(claim.amountClaimed) }}</td>
          <td class="px-4 py-3"><ClaimStatusBadge :status="claim.status" /></td>
          <td v-if="showReviewer" class="px-4 py-3" data-test="reviewer">
            <template v-if="claim.reviewer">{{ reviewerName(claim.reviewer) }}</template>
            <span v-else class="text-slate-400">—</span>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import { RouterLink } from 'vue-router'
import { CLAIM_TYPES, type Claim } from '@/api/claims'
import { formatDate, formatMoney } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import ClaimStatusBadge from './ClaimStatusBadge.vue'

defineProps<{ claims: Claim[]; showCustomer?: boolean; showReviewer?: boolean }>()

const auth = useAuthStore()
const reviewerName = (reviewer: NonNullable<Claim['reviewer']>) =>
  reviewer.id === auth.user?.id ? 'You' : reviewer.fullName
</script>
