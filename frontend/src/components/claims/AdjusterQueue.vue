<template>
  <div>
    <QueueSummaryTiles
      :active="filters.status"
      :refresh-key="loads"
      @filter="(status) => apply({ status, page: 0 })"
    />

    <h2 class="mt-8 text-lg font-semibold">Claims</h2>
    <form
      class="mt-4 flex flex-wrap items-end gap-3"
      @submit.prevent="apply({ search: search, page: 0 })"
    >
      <label class="text-sm">
        <span class="block font-medium text-slate-700 dark:text-slate-300">Status</span>
        <select
          :value="filters.status ?? ''"
          class="mt-1 rounded-lg border border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 py-2 pr-10 pl-3"
          @change="
            apply({ status: ($event.target as HTMLSelectElement).value as ClaimStatus, page: 0 })
          "
        >
          <option value="">All</option>
          <option v-for="(label, value) in CLAIM_STATUSES" :key="value" :value="value">
            {{ label }}
          </option>
        </select>
      </label>
      <label class="text-sm">
        <span class="block font-medium text-slate-700 dark:text-slate-300">Type</span>
        <select
          :value="filters.type ?? ''"
          class="mt-1 rounded-lg border border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 py-2 pr-10 pl-3"
          @change="
            apply({ type: ($event.target as HTMLSelectElement).value as ClaimType, page: 0 })
          "
        >
          <option value="">All</option>
          <option v-for="(label, value) in CLAIM_TYPES" :key="value" :value="value">
            {{ label }}
          </option>
        </select>
      </label>
      <label
        class="flex items-center gap-2 py-2 text-sm font-medium text-slate-700 dark:text-slate-300"
      >
        <input
          type="checkbox"
          data-test="mine"
          :checked="filters.mine"
          class="h-4 w-4 rounded border-slate-300 dark:border-slate-600"
          @change="apply({ mine: ($event.target as HTMLInputElement).checked, page: 0 })"
        />
        Only claims I review
      </label>
      <label class="min-w-64 flex-1 text-sm">
        <span class="block font-medium text-slate-700 dark:text-slate-300">Search</span>
        <input
          v-model="search"
          type="search"
          placeholder="Claim number, customer name or email"
          class="mt-1 w-full rounded-lg border border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 px-3 py-2"
        />
      </label>
      <button
        type="submit"
        :disabled="loading"
        class="rounded-lg bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-700 disabled:opacity-60"
      >
        {{ loading ? 'Loading…' : 'Search' }}
      </button>
    </form>

    <p v-if="error" class="mt-6 text-sm text-red-600 dark:text-red-400" role="alert">{{ error }}</p>
    <p v-else-if="!page" class="mt-6 text-sm text-slate-500 dark:text-slate-400">Loading claims…</p>
    <div
      v-else-if="page.items.length === 0"
      class="mt-6 rounded-lg border border-dashed border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 p-8 text-center text-slate-500 dark:text-slate-400"
    >
      No claims match these filters.
    </div>
    <template v-else>
      <ClaimTable
        class="mt-6"
        :claims="page.items"
        show-customer
        show-reviewer
        :sort="filters.sort ?? NEWEST_FIRST"
        @sort="(sort) => apply({ sort, page: 0 })"
      />
      <div
        class="mt-4 flex items-center justify-between text-sm text-slate-600 dark:text-slate-400"
      >
        <div class="flex items-center gap-4">
          <span>{{ page.totalItems }} {{ page.totalItems === 1 ? 'claim' : 'claims' }}</span>
          <!-- What's shown, every page: the applied filters and sort, not unsubmitted search text -->
          <button
            type="button"
            data-test="export"
            :disabled="exporting"
            class="rounded border border-slate-300 dark:border-slate-600 px-3 py-1 font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-60"
            @click="exportCsv"
          >
            {{ exporting ? 'Exporting…' : 'Export CSV' }}
          </button>
          <span v-if="page.totalItems > MAX_EXPORT_ROWS" data-test="export-limit">
            Exports the first {{ MAX_EXPORT_ROWS.toLocaleString('en-US') }}
          </span>
          <span
            v-if="exportError"
            class="text-red-600 dark:text-red-400"
            role="alert"
            data-test="export-error"
          >
            {{ exportError }}
          </span>
        </div>
        <div v-if="page.totalPages > 1" class="flex items-center gap-3">
          <button
            type="button"
            :disabled="page.page === 0"
            class="rounded border border-slate-300 dark:border-slate-600 px-3 py-1 disabled:opacity-40"
            @click="apply({ page: page.page - 1 })"
          >
            Previous
          </button>
          <span>Page {{ page.page + 1 }} of {{ page.totalPages }}</span>
          <button
            type="button"
            :disabled="page.page + 1 >= page.totalPages"
            class="rounded border border-slate-300 dark:border-slate-600 px-3 py-1 disabled:opacity-40"
            @click="apply({ page: page.page + 1 })"
          >
            Next
          </button>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  CLAIM_STATUSES,
  CLAIM_TYPES,
  MAX_EXPORT_ROWS,
  exportClaims,
  listClaims,
  type Claim,
  type ClaimFilters,
  type ClaimSortKey,
  type ClaimSorting,
  type ClaimStatus,
  type ClaimType,
  type Page,
} from '@/api/claims'
import { ApiError } from '@/api/http'
import ClaimTable from './ClaimTable.vue'
import QueueSummaryTiles from './QueueSummaryTiles.vue'

const route = useRoute()
const router = useRouter()

const text = (value: unknown) => (typeof value === 'string' && value ? value : undefined)

const NEWEST_FIRST: ClaimSorting = { by: 'SUBMITTED', direction: 'DESC' }
const SORT_KEYS: ClaimSortKey[] = [
  'SUBMITTED',
  'REFERENCE',
  'CUSTOMER',
  'TYPE',
  'INCIDENT_DATE',
  'AMOUNT',
  'STATUS',
  'REVIEWER',
]

/** The sort in the URL; a hand-edited or stale value falls back to newest first instead of an error. */
function sortFromQuery(by: unknown, direction: unknown): ClaimSorting | undefined {
  if (!SORT_KEYS.includes(by as ClaimSortKey)) return undefined
  return { by: by as ClaimSortKey, direction: direction === 'ASC' ? 'ASC' : 'DESC' }
}

// Filters live in the URL, so a filtered view can be bookmarked and the back button works
const filters = computed<ClaimFilters>(() => ({
  status: text(route.query.status) as ClaimStatus | undefined,
  type: text(route.query.type) as ClaimType | undefined,
  search: text(route.query.search),
  mine: route.query.mine === 'true',
  sort: sortFromQuery(route.query.sort, route.query.direction),
  page: Number(route.query.page) || 0,
}))

const exporting = ref(false)
const exportError = ref('')

async function exportCsv() {
  exporting.value = true
  exportError.value = ''
  try {
    await exportClaims(filters.value)
  } catch (e) {
    exportError.value = e instanceof ApiError ? e.message : 'Could not export claims.'
  } finally {
    exporting.value = false
  }
}

// Coming back to the tab refreshes the queue, but not if it loaded moments ago
const REFRESH_ON_RETURN_AFTER_MS = 30_000
// Refreshing the same filters again is ignored this soon after a load, so repeated clicks
// can't flood the free-tier server
const REPEAT_REFRESH_AFTER_MS = 5_000

const search = ref(filters.value.search ?? '')
const page = ref<Page<Claim> | null>(null)
const error = ref('')
/** Counts every load, so the summary tiles refresh alongside the list. */
const loads = ref(0)
let lastLoadedAt = 0
const loading = ref(false)

async function load() {
  const request = ++loads.value
  lastLoadedAt = Date.now()
  loading.value = true
  error.value = ''
  try {
    const result = await listClaims(filters.value)
    // A slower, older request must not overwrite a newer one
    if (request === loads.value) page.value = result
  } catch (e) {
    if (request === loads.value)
      error.value = e instanceof ApiError ? e.message : 'Could not load claims.'
  } finally {
    if (request === loads.value) loading.value = false
  }
}

/** Reloads the same filters, unless a load is running or just finished. */
function refresh(minGapMs: number) {
  if (loading.value || Date.now() - lastLoadedAt < minGapMs) return
  load()
}

function apply(changes: Partial<ClaimFilters>) {
  const next = { ...filters.value, ...changes }
  const query: Record<string, string> = {}
  if (next.status) query.status = next.status
  if (next.type) query.type = next.type
  if (next.search?.trim()) query.search = next.search.trim()
  if (next.mine) query.mine = 'true'
  if (next.sort && !(next.sort.by === 'SUBMITTED' && next.sort.direction === 'DESC')) {
    query.sort = next.sort.by
    query.direction = next.sort.direction
  }
  if (next.page) query.page = String(next.page)
  // Same filters means the URL won't change and the watch below won't fire, so load directly:
  // pressing Search again must always fetch the latest claims
  if (sameQuery(query, route.query)) refresh(REPEAT_REFRESH_AFTER_MS)
  else router.push({ query })
}

function sameQuery(a: Record<string, string>, b: Record<string, unknown>) {
  const keys = Object.keys(b)
  return keys.length === Object.keys(a).length && keys.every((key) => a[key] === b[key])
}

watch(filters, load, { immediate: true })
// An export error was about the previous view, not this one
watch(filters, () => (exportError.value = ''))

function refreshOnReturn() {
  if (document.visibilityState === 'visible') refresh(REFRESH_ON_RETURN_AFTER_MS)
}
onMounted(() => document.addEventListener('visibilitychange', refreshOnReturn))
onBeforeUnmount(() => document.removeEventListener('visibilitychange', refreshOnReturn))
</script>
