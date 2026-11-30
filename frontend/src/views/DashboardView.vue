<template>
  <section v-if="auth.user">
    <p class="text-sm font-medium text-sky-600">
      {{ auth.isAdjuster ? 'Adjuster' : 'Customer' }}
    </p>
    <h1 class="mt-1 text-2xl font-bold">Welcome, {{ auth.user.fullName }}</h1>
    <div
      class="mt-8 rounded-lg border border-dashed border-slate-300 bg-white p-8 text-center text-slate-500"
    >
      <template v-if="auth.isAdjuster">Claims waiting for review will appear here.</template>
      <template v-else>Your claims will appear here. Submitting a claim is coming next.</template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>
