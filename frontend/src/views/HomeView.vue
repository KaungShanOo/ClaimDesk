<template>
  <section>
    <h1 class="text-3xl font-bold">Insurance claims, from submission to decision</h1>
    <p class="mt-3 max-w-2xl text-slate-600">
      Customers submit claims with photos and documents. Adjusters review them and move each claim
      through to a decision.
    </p>
    <p class="mt-8 inline-flex items-center gap-2 text-sm font-medium" data-test="api-status">
      <span class="h-2.5 w-2.5 rounded-full" :class="dotClass"></span>
      {{ label }}
    </p>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

type ApiStatus = 'checking' | 'up' | 'down'

const status = ref<ApiStatus>('checking')

const label = computed(
  () => ({ checking: 'Checking API…', up: 'API is up', down: 'API is unreachable' })[status.value],
)
const dotClass = computed(
  () => ({ checking: 'bg-slate-400', up: 'bg-emerald-500', down: 'bg-red-500' })[status.value],
)

onMounted(async () => {
  try {
    const res = await fetch('/api/ping')
    status.value = res.ok ? 'up' : 'down'
  } catch {
    status.value = 'down'
  }
})
</script>
