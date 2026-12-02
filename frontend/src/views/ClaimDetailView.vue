<template>
  <div class="mx-auto max-w-3xl">
    <RouterLink to="/dashboard" class="text-sm text-sky-600 dark:text-sky-400 hover:underline"
      >← Back to claims</RouterLink
    >

    <p v-if="error" class="mt-6 text-red-600 dark:text-red-400" role="alert">{{ error }}</p>
    <p v-else-if="!claim" class="mt-6 text-slate-500 dark:text-slate-400">Loading claim…</p>
    <template v-else>
      <div class="mt-2 flex flex-wrap items-center gap-3">
        <h1 class="text-2xl font-bold">{{ claim.reference }}</h1>
        <ClaimStatusBadge :status="claim.status" />
      </div>
      <p class="mt-1 text-sm text-slate-500 dark:text-slate-400">
        Submitted {{ formatDate(claim.createdAt) }}
      </p>

      <dl
        class="mt-8 grid gap-6 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 p-6 sm:grid-cols-2"
      >
        <div>
          <dt
            class="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
          >
            Type
          </dt>
          <dd class="mt-1">{{ CLAIM_TYPES[claim.type] }}</dd>
        </div>
        <div>
          <dt
            class="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
          >
            Amount claimed
          </dt>
          <dd class="mt-1 tabular-nums">{{ formatMoney(claim.amountClaimed) }}</dd>
        </div>
        <div>
          <dt
            class="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
          >
            Date of incident
          </dt>
          <dd class="mt-1">{{ formatDate(claim.incidentDate) }}</dd>
        </div>
        <div v-if="auth.isAdjuster">
          <dt
            class="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
          >
            Customer
          </dt>
          <dd class="mt-1">{{ claim.customer.fullName }} · {{ claim.customer.email }}</dd>
        </div>
        <div v-if="auth.isAdjuster && claim.reviewer">
          <dt
            class="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
          >
            Reviewer
          </dt>
          <dd class="mt-1" data-test="reviewer">
            {{ claim.reviewer.fullName
            }}<span
              v-if="claim.reviewer.id === auth.user?.id"
              class="text-slate-500 dark:text-slate-400"
            >
              (you)</span
            >
          </dd>
        </div>
        <div class="sm:col-span-2">
          <dt
            class="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400"
          >
            What happened
          </dt>
          <dd class="mt-1 whitespace-pre-line">{{ claim.description }}</dd>
        </div>
      </dl>

      <ClaimActions
        v-if="claim.nextStatuses.length > 0 || claim.canTakeOver"
        :key="`${claim.status}-${claim.reviewer?.id}`"
        class="mt-6"
        :claim="claim"
        @updated="claim = $event"
      />

      <CustomerClaimActions v-if="claim.editable" class="mt-6" :claim="claim" />

      <ClaimDocuments
        class="mt-8"
        :claim-id="claim.id"
        :documents="claim.documents"
        :can-upload="canUpload"
        :can-remove="claim.editable"
        @uploaded="onDocumentAdded"
        @removed="onDocumentRemoved"
      />

      <section class="mt-8">
        <h2 class="font-semibold">History</h2>
        <ClaimHistory class="mt-4" :history="claim.history" />
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import ClaimActions from '@/components/claims/ClaimActions.vue'
import ClaimDocuments from '@/components/claims/ClaimDocuments.vue'
import ClaimHistory from '@/components/claims/ClaimHistory.vue'
import ClaimStatusBadge from '@/components/claims/ClaimStatusBadge.vue'
import CustomerClaimActions from '@/components/claims/CustomerClaimActions.vue'
import { CLAIM_TYPES, getClaim, type Attachment, type ClaimDetail } from '@/api/claims'
import { ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { formatDate, formatMoney } from '@/utils/format'

const props = defineProps<{ id: string }>()

const auth = useAuthStore()
const claim = ref<ClaimDetail | null>(null)
const error = ref('')

// Customers add documents to their own claims until a decision is made
const canUpload = computed(
  () => !auth.isAdjuster && !!claim.value && !['APPROVED', 'REJECTED'].includes(claim.value.status),
)

// Each load gets a number, so a slow reply never overwrites a newer one
let latestLoad = 0

/**
 * Reloads the claim in place, without the loading state, after a change made from this page: the server records
 * it in the history, so the page shows that too. If reloading fails, the page keeps what it shows.
 */
async function refresh() {
  const load = ++latestLoad
  try {
    const fresh = await getClaim(props.id)
    if (load === latestLoad && fresh.id === claim.value?.id) claim.value = fresh
  } catch {
    // the change itself succeeded and already shows; the history catches up on the next visit
  }
}

// Show the change at once, then reload for its history entry
function onDocumentAdded(document: Attachment) {
  claim.value?.documents.push(document)
  void refresh()
}

function onDocumentRemoved(id: string) {
  if (claim.value) claim.value.documents = claim.value.documents.filter((d) => d.id !== id)
  void refresh()
}

watch(
  () => props.id,
  async (id) => {
    const load = ++latestLoad
    claim.value = null
    error.value = ''
    try {
      const loaded = await getClaim(id)
      if (load === latestLoad) claim.value = loaded
    } catch (e) {
      if (load !== latestLoad) return
      error.value =
        e instanceof ApiError && (e.status === 404 || e.status === 400)
          ? "We couldn't find that claim."
          : 'Could not load this claim.'
    }
  },
  { immediate: true },
)
</script>
