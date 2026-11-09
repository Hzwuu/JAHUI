<script setup lang="ts">
import { useAppStore } from '@/stores/app'

const appStore = useAppStore()
</script>

<template>
  <main
    class="flex min-h-screen flex-col items-center justify-center gap-6 bg-[#0d0b1e] px-6 text-center text-indigo-100"
  >
    <h1 class="text-4xl font-light tracking-widest sm:text-5xl">
      🌙 {{ appStore.appName }}
    </h1>
    <p class="text-sm text-indigo-300/80">月影塔罗 · 项目骨架已就绪(第 1 阶段)</p>
    <p class="text-xs text-indigo-400/60">
      Vue 3 + TypeScript + Vite + Pinia + Vue Router + Tailwind CSS
    </p>
  </main>
</template>
