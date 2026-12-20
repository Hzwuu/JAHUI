<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ApiError, aiBudgetExhaustedMessage, errorMessage } from '@/api/http'
import { requestInterpretation, type Interpretation } from '@/api/tarot'
import { useAppStore } from '@/stores/app'

const props = defineProps<{ sessionId: string; hideEntry?: boolean }>()
const app = useAppStore()
const task = ref<Interpretation | null>(null)
const busy = ref(false)
const error = ref('')
const pollingPaused = ref(false)
const budgetBlocked = ref(false)
const budgetFailure = computed(() => task.value?.errorCode === 'BUDGET_EXHAUSTED')
const content = computed(() => task.value?.content)
const active = computed(() => task.value?.status === 'PENDING' || task.value?.status === 'RUNNING')
function gentleMessage(message: string) {
  if (message === aiBudgetExhaustedMessage) return '本轮月下心语额度已用完。已保存的心语仍可随时回看。'
  return message.replaceAll('AI 解读', '月下心语')
}
let timer: ReturnType<typeof setTimeout> | undefined
let request: AbortController | undefined
let pollingDeadline = 0
let listenRequested = false

function cancel() {
  listenRequested = false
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
      if (listenRequested) {
        listenRequested = false
        if (!error.value && task.value?.status === 'NONE') void refresh('create')
      }
    }
  }
}

// Called only by the user's card-screen button. Reopening existing work never creates another task.
function listen() {
  if (task.value?.status === 'NONE' && !request) void refresh('create')
  else if ((!task.value || task.value.status === 'NONE') && !error.value) listenRequested = true
}
defineExpose({ listen })

watch(() => [props.sessionId, app.session?.token], () => {
  cancel()
  task.value = null
  busy.value = false
  void refresh()
}, { immediate: true })
onBeforeUnmount(cancel)
</script>

<template>
  <section class="interpretation" aria-labelledby="interpretation-heading" :aria-busy="busy || active">
    <div class="interpretation-heading">
      <h2 id="interpretation-heading">月下心语</h2>
      <span v-if="task" class="task-label">{{ { NONE: '等待你的倾听', PENDING: '已排队', RUNNING: '正在写下心语', SUCCESS: '心语已抵达', FAILED: '暂未完成' }[task.status] }}</span>
    </div>
    <p v-if="task?.status === 'NONE' && !error" class="interpretation-intro">让这次牌面，轻轻回应你的心事。准备好时，再开启这份专属解读。</p>
    <p v-if="error" class="error" role="alert">{{ gentleMessage(error) }}</p>
    <p v-if="busy && !task" role="status">正在寻回这份心语…</p>
    <button v-if="!hideEntry && task?.status === 'NONE' && !error" class="primary" type="button"
      :disabled="busy" @click="refresh('create')">聆听牌语</button>
    <div v-else-if="active && !budgetBlocked && !error" role="status">
      <p>{{ task?.status === 'RUNNING' ? '正在为你写下心语，请稍候…' : '心语已排队，正在等待开始…' }}</p>
      <p v-if="pollingPaused">等候稍久，已暂停自动刷新。你可以手动查看进度，稍后也能从历史回来。</p>
    </div>
    <div v-else-if="task?.status === 'FAILED'">
      <p>这次心语暂未完成，你的牌面已经保存。</p>
      <p v-if="budgetFailure">{{ gentleMessage(aiBudgetExhaustedMessage) }}</p>
      <p v-else-if="task.errorMessage">{{ gentleMessage(task.errorMessage) }}</p>
      <p v-if="!task.retryable && !budgetFailure">本次已达到尝试上限，暂时无法再次生成。</p>
      <button v-if="task.retryable && !budgetFailure && !error" class="secondary" type="button" :disabled="busy"
        @click="refresh('retry')">再听一次 · 重试</button>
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
      @click="refresh()">查看心语进度</button>
  </section>
</template>

<style scoped>
.interpretation {
  --gold: #f4d79b;
  --gold-ink: #281c18;
  --muted: #d8d9ee;
  --surface: #18223a;
  --line: #8990ac;
  color: #fff4de;
  margin-block-start: 1.5rem;
  padding: clamp(1rem, 4vw, 1.5rem);
  border: 1px solid #8990ac;
  border-radius: 1rem;
  background: linear-gradient(165deg, #151e35, #10172c);
  overflow-wrap: anywhere;
}
.interpretation :is(h2, h3, h4) { color: #f4d79b; }
.interpretation-heading { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:.5rem; margin-bottom:1rem; }
.interpretation-heading h2 { margin:0; }
.task-label { font-size:.78rem; color:var(--muted); padding:.2rem .6rem; border:1px solid #8990ac; border-radius:2rem; background: #18223a; }
.interpretation-intro { color:var(--muted); line-height:1.8; margin-bottom:1.2rem; }
.interpretation-content { display: grid; gap: 1.25rem; line-height:1.9; }
.interpretation-content h3 { margin:0; }
.interpretation-content p { margin:.6rem 0 0; white-space:pre-wrap; }
.interpretation-content li { padding-left:.25rem; margin-block:.65rem; }
.interpretation-content :is(article, section) { border-top: 1px solid #8990ac52; padding-block-start: .7rem; }
.interpretation-content h4 { margin: 0; }
.interpretation-content ul { padding-inline-start: 1.25rem; }
.interpretation-note { color: #d8d9ee; font-size: .9rem; }
</style>
