<template>
  <label class="block">
    <span class="text-sm font-medium text-slate-700 dark:text-slate-300">{{ label }}</span>
    <input
      v-model="model"
      :type="type"
      :autocomplete="autocomplete"
      :min="min"
      :max="max"
      :step="step"
      :aria-invalid="!!error"
      required
      class="mt-1 block w-full rounded-lg border bg-white dark:bg-slate-900 px-3 py-2 shadow-sm outline-none focus:ring-2 focus:ring-sky-500"
      :class="error ? 'border-red-400' : 'border-slate-300 dark:border-slate-600'"
    />
    <span v-if="error" class="mt-1 block text-sm text-red-600 dark:text-red-400">{{ error }}</span>
  </label>
</template>

<script setup lang="ts">
const model = defineModel<string>({ required: true })

defineProps<{
  label: string
  type?: string
  autocomplete?: string
  error?: string
  min?: string
  max?: string
  step?: string
}>()
</script>
