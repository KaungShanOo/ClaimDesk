<template>
  <div
    class="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900"
  >
    <table class="min-w-full text-sm">
      <thead
        class="bg-slate-50 dark:bg-slate-950 text-left text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
      >
        <tr>
          <th
            v-for="column in columns"
            :key="column.key"
            class="px-4 py-3"
            :class="{ 'text-right': column.numeric }"
            :aria-sort="ariaSort(column.key)"
          >
            <button
              v-if="sort"
              type="button"
              class="inline-flex items-center gap-1 uppercase tracking-wide hover:text-slate-800 dark:hover:text-slate-200"
              :class="{ 'text-slate-800 dark:text-slate-200': sort.by === column.key }"
              :data-test="`sort-${column.key}`"
              @click="sortBy(column)"
            >
              {{ column.label }}
              <span aria-hidden="true" class="w-3 text-center">{{ arrow(column.key) }}</span>
            </button>
            <template v-else>{{ column.label }}</template>
          </th>
        </tr>
      </thead>
      <tbody class="divide-y divide-slate-100 dark:divide-slate-800">
        <tr
          v-for="claim in claims"
          :key="claim.id"
          class="hover:bg-slate-50 dark:hover:bg-slate-800"
        >
          <td class="px-4 py-3 font-medium">
            <RouterLink
              :to="`/claims/${claim.id}`"
              class="text-sky-700 dark:text-sky-400 hover:underline"
            >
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
            <span v-else class="text-slate-400 dark:text-slate-500">—</span>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import {
  CLAIM_TYPES,
  type Claim,
  type ClaimSortKey,
  type ClaimSorting,
  type SortDirection,
} from '@/api/claims'
import { formatDate, formatMoney } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import ClaimStatusBadge from './ClaimStatusBadge.vue'

const props = defineProps<{
  claims: Claim[]
  showCustomer?: boolean
  showReviewer?: boolean
  /** The current order; when given, the column headers sort the list */
  sort?: ClaimSorting
}>()
const emit = defineEmits<{ sort: [sorting: ClaimSorting] }>()

interface Column {
  key: ClaimSortKey
  label: string
  numeric?: boolean
  /** The first click shows the most useful end first: latest dates and largest amounts */
  firstDirection: SortDirection
}

const columns = computed(() =>
  (
    [
      { key: 'REFERENCE', label: 'Claim', firstDirection: 'ASC' },
      props.showCustomer && { key: 'CUSTOMER', label: 'Customer', firstDirection: 'ASC' },
      { key: 'TYPE', label: 'Type', firstDirection: 'ASC' },
      { key: 'INCIDENT_DATE', label: 'Incident', firstDirection: 'DESC' },
      { key: 'AMOUNT', label: 'Amount', numeric: true, firstDirection: 'DESC' },
      { key: 'STATUS', label: 'Status', firstDirection: 'ASC' },
      props.showReviewer && { key: 'REVIEWER', label: 'Reviewer', firstDirection: 'ASC' },
    ] as const
  ).filter((column): column is Column => Boolean(column)),
)

function sortBy(column: Column) {
  const direction =
    props.sort?.by === column.key
      ? props.sort.direction === 'ASC'
        ? 'DESC'
        : 'ASC'
      : column.firstDirection
  emit('sort', { by: column.key, direction })
}

function ariaSort(key: ClaimSortKey) {
  if (!props.sort) return undefined
  if (props.sort.by !== key) return 'none'
  return props.sort.direction === 'ASC' ? 'ascending' : 'descending'
}

const arrow = (key: ClaimSortKey) =>
  props.sort?.by !== key ? '' : props.sort.direction === 'ASC' ? '▲' : '▼'

const auth = useAuthStore()
const reviewerName = (reviewer: NonNullable<Claim['reviewer']>) =>
  reviewer.id === auth.user?.id ? 'You' : reviewer.fullName
</script>
