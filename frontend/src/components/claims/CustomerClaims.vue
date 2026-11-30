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
    <p v-if="error" class="mt-4 text-sm text-red-600" role="alert">{{ error }}</p>
    <p v-else-if="!page" class="mt-4 text-sm text-slate-500">Loading claims…</p>
    <div
      v-else-if="page.items.length === 0"
      class="mt-4 rounded-lg border border-dashed border-slate-300 bg-white p-8 text-center text-slate-500"
    >
      You haven't submitted any claims yet.
    </div>
    <ClaimTable v-else class="mt-4" :claims="page.items" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { listClaims, type Claim, type Page } from '@/api/claims'
import { ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import ClaimTable from './ClaimTable.vue'

const auth = useAuthStore()
const page = ref<Page<Claim> | null>(null)
const error = ref('')

onMounted(async () => {
  try {
    // One page of up to 50 (the server's limit) covers a customer's claims; paging can come later if needed
    page.value = await listClaims(auth.token, {}, 50)
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Could not load your claims.'
  }
})
</script>
