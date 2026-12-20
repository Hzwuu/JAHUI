<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { formatReadingTime, interpretationLabels, loadHistory, type Page, type ReadingSummary } from '@/api/tarot'
import { errorMessage } from '@/api/http'
import { useAppStore } from '@/stores/app'

const app = useAppStore()
const route = useRoute()
const router = useRouter()
const page = computed(() => {
  const value = typeof route.query.page === 'string' ? Number(route.query.page) : 1
  return Number.isSafeInteger(value) && value > 0 ? value : 1
})
const history = ref<Page<ReadingSummary> | null>(null)
const loading = ref(true)
const error = ref('')
const pageCount = computed(() => history.value ? Math.max(1, Math.ceil(history.value.total / history.value.size)) : 1)
let controller: AbortController | undefined

async function fetchHistory() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  const token = app.session?.token
  if (!token) return
  loading.value = true
  error.value = ''
  try {
    const result = await loadHistory(token, page.value, request.signal)
    if (!request.signal.aborted) {
      history.value = result
      loading.value = false
      await nextTick()
      await new Promise<void>(resolve => requestAnimationFrame(() => resolve()))
      const restore = typeof route.query.restoreY === 'string' ? Number(route.query.restoreY) : 0
      if (!request.signal.aborted) window.scrollTo({ top: Number.isFinite(restore) && restore > 0 ? restore : 0, behavior: 'instant' })
    }
  } catch (reason) {
    if (!request.signal.aborted) error.value = errorMessage(reason)
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}

function changePage(value: number) {
  if (loading.value || value < 1 || value > pageCount.value) return
  void router.replace({ query: { page: String(value) } })
}
function openRecord(event: MouseEvent, id: number) {
  if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button !== 0) return
  event.preventDefault()
  void router.push({ name: 'history-detail', params: { id }, query: { page: String(page.value), from: 'history', listY: String(Math.round(window.scrollY)) } })
}

watch(page, fetchHistory, { immediate: true })
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <main class="page">
    <header class="page-heading">
      <p class="eyebrow">☾ 月光手记</p>
      <h1>我的历史</h1>
      <p class="page-intro">让每一次探索，都有迹可循。</p>
    </header>
    <p v-if="loading" role="status">正在加载历史…</p>
    <template v-else-if="error">
      <p class="error" role="alert">{{ error }}</p>
      <button class="secondary" type="button" @click="fetchHistory">重新加载</button>
    </template>
    <template v-else-if="history?.records.length">
      <ul class="history-list">
        <li v-for="row in history.records" :key="row.sessionId">
          <a :href="router.resolve({ name: 'history-detail', params: { id: row.sessionId }, query: { page: String(page) } }).href" @click="openRecord($event, row.sessionId)">
            <span class="history-title">{{ row.question?.trim() || row.spreadNameZh || '占卜记录' }}</span>
            <span class="history-meta">{{ formatReadingTime(row.createdAt) }} · {{ row.drawCount }} 张牌</span>
            <span v-if="row.interpretationStatus" class="history-meta">
              月下心语 · {{ interpretationLabels[row.interpretationStatus] }}
            </span>
          </a>
        </li>
      </ul>
      <nav v-if="pageCount > 1" class="actions" aria-label="历史分页">
        <button class="secondary" :disabled="page <= 1" @click="changePage(page - 1)">上一页</button>
        <span>{{ page }} / {{ pageCount }}</span>
        <button class="secondary" :disabled="page >= pageCount" @click="changePage(page + 1)">下一页</button>
      </nav>
    </template>
    <template v-else>
      <p>还没有占卜记录。</p>
      <RouterLink class="primary" :to="{ name: 'home' }">去抽牌</RouterLink>
    </template>
  </main>
</template>
