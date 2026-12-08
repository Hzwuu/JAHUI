<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ApiError, aiBudgetExhaustedMessage, errorMessage } from '@/api/http'
import { requestInterpretation, type Interpretation } from '@/api/tarot'
import { useAppStore } from '@/stores/app'

const props = defineProps<{ sessionId: string }>()
const app = useAppStore()
const task = ref<Interpretation | null>(null)
const busy = ref(false)
const error = ref('')
const pollingPaused = ref(false)
const budgetBlocked = ref(false)
const budgetFailure = computed(() => task.value?.errorCode === 'BUDGET_EXHAUSTED')
const content = computed(() => task.value?.content)
const active = computed(() => task.value?.status === 'PENDING' || task.value?.status === 'RUNNING')
let timer: ReturnType<typeof setTimeout> | undefined
let request: AbortController | undefined
let pollingDeadline = 0

function cancel() {
  clearTimeout(timer)
  request?.abort()
  request = undefined
}

async function refresh(action: 'load' | 'create' | 'retry' = 'load', manual = true) {
  const token = app.session?.token
  if (!token || request) return
  clearTimeout(timer)
  if (manual) {
    pollingDeadline = Date.now() + 5 * 60 * 1000
    pollingPaused.value = false
  }
  const current = new AbortController()
  request = current
  busy.value = manual
  error.value = ''
  budgetBlocked.value = false
  try {
    const result = await requestInterpretation(token, props.sessionId, action, current.signal)
    if (current.signal.aborted) return
    task.value = result
    if (active.value) {
      const delay = Math.min(10000, Math.max(1000, result.pollAfterMs ?? 2000))
      if (Date.now() + delay < pollingDeadline) {
        timer = setTimeout(() => void refresh('load', false), delay)
      } else {
        pollingPaused.value = true
      }
    }
  } catch (reason) {
    if (!current.signal.aborted) {
      error.value = errorMessage(reason)
      budgetBlocked.value = reason instanceof ApiError && reason.status === 429
        && reason.message === aiBudgetExhaustedMessage
    }
  } finally {
    if (request === current) {
      request = undefined
      busy.value = false
    }
  }
}

watch(() => [props.sessionId, app.session?.token], () => {
  cancel()
  task.value = null
  busy.value = false
  void refresh()
}, { immediate: true })
onBeforeUnmount(cancel)
</script>

<template>
  <section class="interpretation" aria-labelledby="interpretation-heading">
    <h2 id="interpretation-heading">AI 解读</h2>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="busy && !task" role="status">正在读取解读…</p>
    <button v-if="task?.status === 'NONE' && !error" class="primary" type="button"
      :disabled="busy" @click="refresh('create')">生成 AI 解读</button>
    <div v-else-if="active && !budgetBlocked && !error" role="status">
      <p>{{ task?.status === 'RUNNING' ? '正在生成解读…' : '解读已排队，等待开始…' }}</p>
      <p v-if="pollingPaused">已暂停自动刷新，可以手动查看进度。</p>
    </div>
    <div v-else-if="task?.status === 'FAILED'">
      <p>这次解读没有完成。</p>
      <p v-if="budgetFailure">{{ aiBudgetExhaustedMessage }}</p>
      <p v-else-if="task.errorMessage">{{ task.errorMessage }}</p>
      <p v-if="!task.retryable && !budgetFailure">已达到尝试上限。</p>
      <button v-if="task.retryable && !budgetFailure && !error" class="secondary" type="button" :disabled="busy"
        @click="refresh('retry')">重新生成</button>
    </div>
    <div v-else-if="task?.status === 'SUCCESS' && content" class="interpretation-content">
      <h3>{{ content.overallTheme }}</h3>
      <p>{{ content.summary }}</p>
      <article v-for="card in content.cardInterpretations" :key="card.positionOrder">
        <h4>{{ card.positionName }} · {{ card.cardName }} · {{ card.orientation === 'REVERSED' ? '逆位' : '正位' }}</h4>
        <p>{{ card.interpretation }}</p>
      </article>
      <section v-for="section in [{ title: '牌面联系', items: content.connections },
        { title: '建议', items: content.advice }, { title: '反思问题', items: content.reflectionQuestions }]"
        v-show="section.items.length" :key="section.title">
        <h4>{{ section.title }}</h4>
        <ul><li v-for="(item, index) in section.items" :key="index">{{ item }}</li></ul>
      </section>
      <p class="interpretation-note">{{ content.safetyNote }}</p>
    </div>
    <button v-if="error || pollingPaused || budgetFailure" class="secondary" type="button" :disabled="busy"
      @click="refresh()">刷新解读状态</button>
  </section>
</template>

<style scoped>
.interpretation {
  margin-block-start: 1.5rem;
  padding: clamp(1rem, 4vw, 1.5rem);
  border: 1px solid rgb(216 181 119 / 28%);
  border-radius: 1rem;
  background: linear-gradient(145deg, #261a34, #1a1425);
  overflow-wrap: anywhere;
}
.interpretation :is(h2, h3, h4) { color: #edcd95; }
.interpretation-content { display: grid; gap: .65rem; }
.interpretation-content :is(article, section) { border-top: 1px solid rgb(216 181 119 / 18%); padding-block-start: .7rem; }
.interpretation-content h4 { margin: 0; }
.interpretation-content ul { padding-inline-start: 1.25rem; }
.interpretation-note { color: #c4afce; font-size: .9rem; }
</style>
