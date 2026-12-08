<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { finishManualDraw, loadSpreads, startManualDraw, type ManualDraft, type Reading, type Spread } from '@/api/tarot'
import { ApiError, errorMessage } from '@/api/http'
import OrbitDraw from '@/components/OrbitDraw.vue'
import { useAppStore } from '@/stores/app'

const app = useAppStore()
const spreads = ref<Spread[]>([])
const selected = ref('')
const question = ref('')
const allowReversed = ref(true)
const loading = ref(true)
const drawing = ref(false)
const error = ref('')
const roundError = ref('')
const cannotRetry = ref(false)
const draft = ref<ManualDraft | null>(null)
const picked = ref<number[]>([])
const reading = ref<Reading | null>(null)
const controller = new AbortController()

async function fetchSpreads() {
  loading.value = true
  error.value = ''
  try {
    const available = await loadSpreads(controller.signal)
    spreads.value = available.filter(spread => spread.code === 'single' || spread.code === 'three')
    selected.value = spreads.value[0]?.code ?? ''
  } catch (reason) {
    if (!controller.signal.aborted) error.value = errorMessage(reason)
  } finally {
    loading.value = false
  }
}

onMounted(fetchSpreads)
onBeforeUnmount(() => controller.abort())

async function start() {
  const token = app.session?.token
  if (drawing.value || draft.value || !selected.value || !token) return
  drawing.value = true
  error.value = ''
  try {
    draft.value = await startManualDraw(token, {
      spreadCode: selected.value,
      question: question.value.trim() || null,
      allowReversed: allowReversed.value,
    }, controller.signal)
  } catch (reason) {
    if (!controller.signal.aborted) error.value = errorMessage(reason)
  } finally {
    drawing.value = false
  }
}

function pick(index: number) {
  const round = draft.value
  if (!round || drawing.value || picked.value.length >= round.positions.length || picked.value.includes(index)) return
  picked.value = [...picked.value, index]
  if (picked.value.length === round.positions.length) void finish()
}

async function finish() {
  const token = app.session?.token
  const round = draft.value
  if (!token || !round || reading.value || drawing.value || cannotRetry.value
      || picked.value.length !== round.positions.length) return
  drawing.value = true
  roundError.value = ''
  try {
    reading.value = await finishManualDraw(token, round.draftId, picked.value, controller.signal)
  } catch (reason) {
    if (!controller.signal.aborted) {
      roundError.value = errorMessage(reason)
      cannotRetry.value = reason instanceof ApiError && [404, 409, 410].includes(reason.status)
    }
  } finally {
    drawing.value = false
  }
}

function backToSetup() {
  if (drawing.value) return
  if (reading.value) question.value = ''
  draft.value = null
  picked.value = []
  reading.value = null
  roundError.value = ''
  cannotRetry.value = false
}
</script>

<template>
  <main class="page" :class="{ 'draw-page': draft }">
    <OrbitDraw v-if="draft" :draft="draft" :picked="picked" :reading="reading" :saving="drawing"
      :save-error="roundError" :cannot-retry="cannotRetry"
      @pick="pick" @retry="finish" @back="backToSetup" />

    <template v-else>
      <header class="page-heading">
        <h1>开始占卜</h1>
      </header>
      <p v-if="loading" role="status">正在加载牌阵…</p>
      <template v-else-if="!spreads.length">
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <p v-else role="status">暂时没有可用牌阵。</p>
        <button class="secondary" type="button" @click="fetchSpreads">重新加载</button>
      </template>
      <form v-else class="reading-form form-stack" @submit.prevent="start">
        <fieldset>
          <legend>选择牌阵</legend>
          <div class="spread-options">
            <label v-for="spread in spreads" :key="spread.code" class="spread-option">
              <input v-model="selected" type="radio" name="spread" :value="spread.code" :disabled="drawing" />
              <span>
                <strong>{{ spread.nameZh }}</strong>
                <small v-if="spread.description">{{ spread.description }}</small>
              </span>
            </label>
          </div>
        </fieldset>

        <label>
          <span>想问什么？ <small>可留空</small></span>
          <textarea v-model="question" name="question" rows="3" maxlength="200" :disabled="drawing" />
        </label>
        <label class="toggle">
          <input v-model="allowReversed" type="checkbox" name="allow-reversed" :disabled="drawing" />
          <span>允许逆位</span>
        </label>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button class="primary" type="submit" :disabled="drawing || !selected">
          {{ drawing ? '正在洗牌…' : '开始抽牌' }}
        </button>
      </form>
    </template>
  </main>
</template>

<style scoped>
.draw-page { padding: 0 .25rem 2rem; }
</style>
