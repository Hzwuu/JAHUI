<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { formatReadingTime, interpretationLabels, loadHistory, type Page, type ReadingSummary } from '@/api/tarot'
import { errorMessage } from '@/api/http'
import { useAppStore } from '@/stores/app'

const app = useAppStore()
const page = ref(1)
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
    if (!request.signal.aborted) history.value = result
  } catch (reason) {
    if (!request.signal.aborted) error.value = errorMessage(reason)
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}

watch(page, fetchHistory, { immediate: true })
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <main class="page">
    <header class="page-heading">
      <h1>我的历史</h1>
    </header>
    <p v-if="loading" role="status">正在加载历史…</p>
    <template v-else-if="error">
      <p class="error" role="alert">{{ error }}</p>
      <button class="secondary" type="button" @click="fetchHistory">重新加载</button>
    </template>
    <template v-else-if="history?.records.length">
      <ul class="history-list">
        <li v-for="row in history.records" :key="row.sessionId">
          <RouterLink :to="{ name: 'history-detail', params: { id: row.sessionId } }">
            <span class="history-title">{{ row.spreadNameZh ?? '占卜记录' }}</span>
            <span class="history-meta">{{ formatReadingTime(row.createdAt) }} · {{ row.drawCount }} 张牌</span>
            <span v-if="row.interpretationStatus" class="history-meta">
              AI · {{ interpretationLabels[row.interpretationStatus] }}
            </span>
            <span v-if="row.question" class="reading-question">{{ row.question }}</span>
          </RouterLink>
        </li>
      </ul>
      <nav v-if="pageCount > 1" class="actions" aria-label="历史分页">
        <button class="secondary" :disabled="page <= 1" @click="page--">上一页</button>
        <span>{{ page }} / {{ pageCount }}</span>
        <button class="secondary" :disabled="page >= pageCount" @click="page++">下一页</button>
      </nav>
    </template>
    <template v-else>
      <p>还没有占卜记录。</p>
      <RouterLink class="primary" :to="{ name: 'home' }">去抽牌</RouterLink>
    </template>
  </main>
</template>
