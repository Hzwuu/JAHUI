<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { formatReadingTime, loadReading, type Draw, type Reading } from '@/api/tarot'
import { errorMessage } from '@/api/http'
import ReadingCards from '@/components/ReadingCards.vue'
import ReadingScreen from '@/components/ReadingScreen.vue'
import CardMeaningSheet from '@/components/CardMeaningSheet.vue'
import { useAppStore } from '@/stores/app'

const route = useRoute()
const app = useAppStore()
const reading = ref<Reading | null>(null)
const loading = ref(true)
const error = ref('')
const canRetry = ref(false)
const pane = ref<'cards' | 'words'>('cards')
const reader = ref<InstanceType<typeof ReadingScreen>>()
const cardsScreen = ref<HTMLElement>()
const inspectedDraw = ref<Draw | null>(null)
const returnPage = computed(() => {
  const page = typeof route.query.page === 'string' ? Number(route.query.page) : 1
  return Number.isSafeInteger(page) && page > 0 ? page : 1
})
const historyDestination = computed(() => {
  if (route.query.from !== 'history') return { name: 'history' }
  const y = typeof route.query.listY === 'string' ? Number(route.query.listY) : 0
  return { name: 'history', query: { page: String(returnPage.value), restoreY: String(Number.isFinite(y) && y > 0 ? y : 0) } }
})
let cardScroll = 0
let controller: AbortController | undefined

async function openWords() {
  cardScroll = window.scrollY
  pane.value = 'words'
  await nextTick()
  window.scrollTo({ top: 0, behavior: 'instant' })
  reader.value?.focusTitle()
  // History navigation only reads existing state; no listen/create/retry call here.
}
async function returnToCards() {
  pane.value = 'cards'
  await nextTick()
  window.scrollTo({ top: cardScroll, behavior: 'instant' })
  cardsScreen.value?.focus({ preventScroll: true })
}

async function fetchDetail() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  const token = app.session?.token
  const id = route.params.id
  reading.value = null
  pane.value = 'cards'
  inspectedDraw.value = null
  error.value = ''
  canRetry.value = false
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
    if (!request.signal.aborted) {
      error.value = errorMessage(reason)
      canRetry.value = true
    }
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}

watch(() => route.params.id, fetchDetail, { immediate: true })
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <main class="page">
    <div v-show="pane === 'cards'" ref="cardsScreen" class="history-cards" tabindex="-1">
    <RouterLink class="back-link" :to="historyDestination">‹ 返回历史</RouterLink>
    <p v-if="loading" role="status">正在加载牌面…</p>
    <template v-else-if="error">
      <p class="error" role="alert">{{ error }}</p>
      <button v-if="canRetry" class="secondary" type="button" @click="fetchDetail">重新加载</button>
    </template>
    <template v-else-if="reading">
      <header class="page-heading">
        <p class="section-label">{{ formatReadingTime(reading.createdAt) }} · {{ reading.spreadNameZh }}</p>
        <h1>本次牌面</h1>
        <p v-if="reading.question" class="reading-question">{{ reading.question }}</p>
      </header>
      <ReadingCards :reading="reading" inspect-only @inspect="order => inspectedDraw = reading?.draws.find(draw => draw.positionOrder === order) ?? null" />
      <button class="primary history-words-button" type="button" @click="openWords">月下心语</button>
    </template>
    </div>
    <ReadingScreen v-if="reading" v-show="pane === 'words'" ref="reader" :reading="reading" @back="returnToCards" />
    <CardMeaningSheet :draw="inspectedDraw" @close="inspectedDraw = null" />
  </main>
</template>

<style scoped>
.history-cards { outline:none; color:var(--text); background:var(--background); }
.page-heading h1 { color:var(--gold); }
.history-words-button { width:100%; margin-top:1rem; }
</style>
