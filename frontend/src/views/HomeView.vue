<template>
  <section>
    <h1 class="text-3xl font-bold">Insurance claims, from submission to decision</h1>
    <p class="mt-3 max-w-2xl text-slate-600 dark:text-slate-400">
      Customers submit claims with photos and documents. Adjusters review them and move each claim
      through to a decision, and customers get an email at every step.
    </p>
    <div class="mt-8 flex flex-wrap items-center gap-4">
      <RouterLink
        to="/login"
        class="rounded-lg bg-sky-600 px-5 py-2.5 font-semibold text-white hover:bg-sky-700"
      >
        {{ DEMO_MODE ? 'Try the demo' : 'Log in' }}
      </RouterLink>
      <p class="inline-flex items-center gap-2 text-sm font-medium" data-test="api-status">
        <span class="h-2.5 w-2.5 rounded-full" :class="dotClass"></span>
        {{ label }}
      </p>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { useServer } from '@/composables/useServer'
import { DEMO_MODE } from '@/config'

const { status } = useServer()

const label = computed(
  () =>
    ({
      checking: 'Checking the server…',
      waking: 'Waking up the server…',
      ready: 'Server is up',
      down: "Server isn't responding",
    })[status.value],
)
const dotClass = computed(
  () =>
    ({
      checking: 'bg-slate-400',
      waking: 'bg-amber-400 animate-pulse',
      ready: 'bg-emerald-500',
      down: 'bg-red-500',
    })[status.value],
)
</script>
