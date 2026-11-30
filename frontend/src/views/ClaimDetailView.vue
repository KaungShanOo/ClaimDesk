<template>
  <div class="mx-auto max-w-3xl">
    <RouterLink to="/dashboard" class="text-sm text-sky-600 hover:underline"
      >← Back to claims</RouterLink
    >

    <p v-if="error" class="mt-6 text-red-600" role="alert">{{ error }}</p>
    <p v-else-if="!claim" class="mt-6 text-slate-500">Loading claim…</p>
    <template v-else>
      <div class="mt-2 flex flex-wrap items-center gap-3">
        <h1 class="text-2xl font-bold">{{ claim.reference }}</h1>
        <ClaimStatusBadge :status="claim.status" />
      </div>
      <p class="mt-1 text-sm text-slate-500">Submitted {{ formatDate(claim.createdAt) }}</p>

      <dl class="mt-8 grid gap-6 rounded-lg border border-slate-200 bg-white p-6 sm:grid-cols-2">
        <div>
          <dt class="text-xs font-semibold uppercase tracking-wide text-slate-500">Type</dt>
          <dd class="mt-1">{{ CLAIM_TYPES[claim.type] }}</dd>
        </div>
        <div>
          <dt class="text-xs font-semibold uppercase tracking-wide text-slate-500">
            Amount claimed
          </dt>
          <dd class="mt-1 tabular-nums">{{ formatMoney(claim.amountClaimed) }}</dd>
        </div>
        <div>
          <dt class="text-xs font-semibold uppercase tracking-wide text-slate-500">
            Date of incident
          </dt>
          <dd class="mt-1">{{ formatDate(claim.incidentDate) }}</dd>
        </div>
        <div v-if="auth.isAdjuster">
          <dt class="text-xs font-semibold uppercase tracking-wide text-slate-500">Customer</dt>
          <dd class="mt-1">{{ claim.customer.fullName }} · {{ claim.customer.email }}</dd>
        </div>
        <div class="sm:col-span-2">
          <dt class="text-xs font-semibold uppercase tracking-wide text-slate-500">
            What happened
          </dt>
          <dd class="mt-1 whitespace-pre-line">{{ claim.description }}</dd>
        </div>
      </dl>
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import ClaimStatusBadge from '@/components/claims/ClaimStatusBadge.vue'
import { CLAIM_TYPES, getClaim, type Claim } from '@/api/claims'
import { ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { formatDate, formatMoney } from '@/utils/format'

const props = defineProps<{ id: string }>()

const auth = useAuthStore()
const claim = ref<Claim | null>(null)
const error = ref('')

watch(
  () => props.id,
  async (id) => {
    claim.value = null
    error.value = ''
    try {
      claim.value = await getClaim(auth.token, id)
    } catch (e) {
      error.value =
        e instanceof ApiError && (e.status === 404 || e.status === 400)
          ? "We couldn't find that claim."
          : 'Could not load this claim.'
    }
  },
  { immediate: true },
)
</script>
