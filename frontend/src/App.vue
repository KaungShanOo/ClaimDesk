<template>
  <div class="min-h-screen bg-slate-50 text-slate-900">
    <header class="border-b border-slate-200 bg-white">
      <div class="mx-auto flex h-16 max-w-5xl items-center px-4">
        <RouterLink to="/" class="text-xl font-bold">
          Claim<span class="text-sky-600">Desk</span>
        </RouterLink>
      </div>
    </header>
    <main class="mx-auto max-w-5xl px-4 py-12">
      <RouterView />
    </main>
  </div>
</template>

<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
</script>
