<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { formatReadingTime, loadReading, type Reading } from '@/api/tarot'
import { errorMessage } from '@/api/http'
import ReadingCards from '@/components/ReadingCards.vue'
import ReadingInterpretation from '@/components/ReadingInterpretation.vue'
import { useAppStore } from '@/stores/app'

const route = useRoute()
const app = useAppStore()
const reading = ref<Reading | null>(null)
const loading = ref(true)
const error = ref('')
let controller: AbortController | undefined

async function fetchDetail() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  const token = app.session?.token
  const id = route.params.id
  reading.value = null
  error.value = ''
  if (!token || typeof id !== 'string' || !/^[1-9]\d*$/.test(id)) {
    error.value = '占卜记录不存在。'
    loading.value = false
    return
  }
  loading.value = true
  try {
    const result = await loadReading(token, id, request.signal)
    if (!request.signal.aborted) reading.value = result
  } catch (reason) {
    if (!request.signal.aborted) error.value = errorMessage(reason)
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}

watch(() => route.params.id, fetchDetail, { immediate: true })
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <main class="page">
    <RouterLink class="back-link" :to="{ name: 'history' }">← 我的历史</RouterLink>
    <p v-if="loading" role="status">正在加载牌面…</p>
    <p v-else-if="error" class="error" role="alert">{{ error }}</p>
    <template v-else-if="reading">
      <header class="page-heading">
        <p class="section-label">{{ formatReadingTime(reading.createdAt) }}</p>
        <h1>{{ reading.spreadNameZh }}</h1>
        <p v-if="reading.question" class="reading-question">{{ reading.question }}</p>
      </header>
      <ReadingCards :reading="reading" />
      <ReadingInterpretation :key="reading.sessionId" :session-id="String(reading.sessionId)" />
    </template>
  </main>
</template>
