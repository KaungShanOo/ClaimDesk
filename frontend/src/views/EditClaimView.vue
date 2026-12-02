<template>
  <div class="mx-auto max-w-xl">
    <RouterLink :to="`/claims/${id}`" class="text-sm text-sky-600 dark:text-sky-400 hover:underline"
      >← Back to the claim</RouterLink
    >

    <p v-if="error" class="mt-6 text-red-600 dark:text-red-400" role="alert">{{ error }}</p>
    <p v-else-if="!claim" class="mt-6 text-slate-500 dark:text-slate-400">Loading claim…</p>
    <template v-else>
      <h1 class="mt-2 text-2xl font-bold">Edit {{ claim.reference }}</h1>
      <p v-if="claim.editable" class="mt-2 text-sm text-slate-600 dark:text-slate-400">
        You can change your claim until an adjuster starts reviewing it.
      </p>
      <p v-else class="mt-6 text-slate-700 dark:text-slate-300" data-test="locked">
        An adjuster has started reviewing this claim, so it can't be changed any more.
      </p>

      <ClaimForm
        v-if="claim.editable"
        class="mt-6"
        :initial="claimForm(claim)"
        submit-label="Save changes"
        busy-label="Saving…"
        :save="save"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import ClaimForm from '@/components/claims/ClaimForm.vue'
import { claimForm, getClaim, updateClaim, type ClaimDetail, type NewClaim } from '@/api/claims'
import { ApiError } from '@/api/http'

const props = defineProps<{ id: string }>()
const router = useRouter()

const claim = ref<ClaimDetail | null>(null)
const error = ref('')

onMounted(async () => {
  try {
    claim.value = await getClaim(props.id)
  } catch (e) {
    error.value =
      e instanceof ApiError && (e.status === 404 || e.status === 400)
        ? "We couldn't find that claim."
        : 'Could not load this claim.'
  }
})

async function save(form: NewClaim) {
  await updateClaim(props.id, form)
  await router.push(`/claims/${props.id}`)
}
</script>
