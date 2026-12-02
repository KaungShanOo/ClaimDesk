<template>
  <div>
    <div class="flex items-center justify-between">
      <h2 class="text-lg font-semibold">My claims</h2>
      <RouterLink
        to="/claims/new"
        class="rounded-lg bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-700"
      >
        New claim
      </RouterLink>
    </div>
    <p v-if="error" class="mt-4 text-sm text-red-600 dark:text-red-400" role="alert">{{ error }}</p>
    <p v-else-if="!page" class="mt-4 text-sm text-slate-500 dark:text-slate-400">Loading claims…</p>
    <div
      v-else-if="page.items.length === 0"
      class="mt-4 rounded-lg border border-dashed border-slate-300 dark:border-slate-600 bg-white dark:bg-slate-900 p-8 text-center text-slate-500 dark:text-slate-400"
    >
      You haven't submitted any claims yet.
    </div>
    <ClaimTable v-else class="mt-4" :claims="page.items" :sort="sort" @sort="changeSort" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { listClaims, type Claim, type ClaimSorting, type Page } from '@/api/claims'
import { ApiError } from '@/api/http'
import ClaimTable from './ClaimTable.vue'

const page = ref<Page<Claim> | null>(null)
const error = ref('')
const sort = ref<ClaimSorting>({ by: 'SUBMITTED', direction: 'DESC' })
let loads = 0

async function load() {
  const request = ++loads
  try {
    // One page of up to 50 (the server's limit) covers a customer's claims; paging can come later if needed.
    // Sorted by the server all the same, so the order stays right if paging is added.
    const result = await listClaims({ sort: sort.value }, 50)
    // A slower, older request must not overwrite a newer one
    if (request === loads) {
      page.value = result
      error.value = ''
    }
  } catch (e) {
    if (request === loads)
      error.value = e instanceof ApiError ? e.message : 'Could not load your claims.'
  }
}

function changeSort(next: ClaimSorting) {
  sort.value = next
  load()
}

onMounted(load)
</script>
