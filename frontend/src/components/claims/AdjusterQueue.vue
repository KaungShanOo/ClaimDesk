<template>
  <div>
    <QueueSummaryTiles :active="filters.status" @filter="(status) => apply({ status, page: 0 })" />

    <h2 class="mt-8 text-lg font-semibold">Claims</h2>
    <form
      class="mt-4 flex flex-wrap items-end gap-3"
      @submit.prevent="apply({ search: search, page: 0 })"
    >
      <label class="text-sm">
        <span class="block font-medium text-slate-700">Status</span>
        <select
          :value="filters.status ?? ''"
          class="mt-1 rounded-lg border border-slate-300 bg-white py-2 pr-10 pl-3"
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
        <span class="block font-medium text-slate-700">Type</span>
        <select
          :value="filters.type ?? ''"
          class="mt-1 rounded-lg border border-slate-300 bg-white py-2 pr-10 pl-3"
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
      <label class="min-w-64 flex-1 text-sm">
        <span class="block font-medium text-slate-700">Search</span>
        <input
          v-model="search"
          type="search"
          placeholder="Claim number, customer name or email"
          class="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2"
        />
      </label>
      <button
        type="submit"
        class="rounded-lg bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-700"
      >
        Search
      </button>
    </form>

    <p v-if="error" class="mt-6 text-sm text-red-600" role="alert">{{ error }}</p>
    <p v-else-if="!page" class="mt-6 text-sm text-slate-500">Loading claims…</p>
    <div
      v-else-if="page.items.length === 0"
      class="mt-6 rounded-lg border border-dashed border-slate-300 bg-white p-8 text-center text-slate-500"
    >
      No claims match these filters.
    </div>
    <template v-else>
      <ClaimTable class="mt-6" :claims="page.items" show-customer />
      <div class="mt-4 flex items-center justify-between text-sm text-slate-600">
        <span>{{ page.totalItems }} {{ page.totalItems === 1 ? 'claim' : 'claims' }}</span>
        <div v-if="page.totalPages > 1" class="flex items-center gap-3">
          <button
            type="button"
            :disabled="page.page === 0"
            class="rounded border border-slate-300 px-3 py-1 disabled:opacity-40"
            @click="apply({ page: page.page - 1 })"
          >
            Previous
          </button>
          <span>Page {{ page.page + 1 }} of {{ page.totalPages }}</span>
          <button
            type="button"
            :disabled="page.page + 1 >= page.totalPages"
            class="rounded border border-slate-300 px-3 py-1 disabled:opacity-40"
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
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  CLAIM_STATUSES,
  CLAIM_TYPES,
  listClaims,
  type Claim,
  type ClaimFilters,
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

// Filters live in the URL, so a filtered view can be bookmarked and the back button works
const filters = computed<ClaimFilters>(() => ({
  status: text(route.query.status) as ClaimStatus | undefined,
  type: text(route.query.type) as ClaimType | undefined,
  search: text(route.query.search),
  page: Number(route.query.page) || 0,
}))

const search = ref(filters.value.search ?? '')
const page = ref<Page<Claim> | null>(null)
const error = ref('')

function apply(changes: Partial<ClaimFilters>) {
  const next = { ...filters.value, ...changes }
  const query: Record<string, string> = {}
  if (next.status) query.status = next.status
  if (next.type) query.type = next.type
  if (next.search?.trim()) query.search = next.search.trim()
  if (next.page) query.page = String(next.page)
  router.push({ query })
}

watch(
  filters,
  async (current) => {
    error.value = ''
    try {
      page.value = await listClaims(current)
    } catch (e) {
      error.value = e instanceof ApiError ? e.message : 'Could not load claims.'
    }
  },
  { immediate: true },
)
</script>
