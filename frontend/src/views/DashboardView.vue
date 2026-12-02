<template>
  <section v-if="auth.user">
    <p class="text-sm font-medium text-sky-600 dark:text-sky-400">
      {{ auth.isAdjuster ? 'Adjuster' : 'Customer' }}
    </p>
    <h1 class="mt-1 text-2xl font-bold">Welcome, {{ auth.user.fullName }}</h1>
    <div class="mt-8">
      <AdjusterQueue v-if="auth.isAdjuster" />
      <CustomerClaims v-else />
    </div>
  </section>
</template>

<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'
import AdjusterQueue from '@/components/claims/AdjusterQueue.vue'
import CustomerClaims from '@/components/claims/CustomerClaims.vue'

const auth = useAuthStore()
</script>
