<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { finishManualDraw, loadReading, loadSpreads, startManualDraw, type Draw, type ManualDraft, type Reading, type Spread } from '@/api/tarot'
import { ApiError, errorMessage } from '@/api/http'
import OrbitDraw from '@/components/OrbitDraw.vue'
import ReadingCards from '@/components/ReadingCards.vue'
import ReadingScreen from '@/components/ReadingScreen.vue'
import CardMeaningSheet from '@/components/CardMeaningSheet.vue'
import { useAppStore } from '@/stores/app'

const app = useAppStore()
const route = useRoute()
const router = useRouter()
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
const restoring = ref(false)
const restoreError = ref('')
const restoreAttempt = ref(0)
const controller = new AbortController()
const pane = ref<'cards' | 'words'>('cards')
const reader = ref<InstanceType<typeof ReadingScreen>>()
const cardsScreen = ref<HTMLElement>()
const inspectedDraw = ref<Draw | null>(null)
let cardScroll = 0

async function openWords() {
  if (!reading.value) return
  if (pane.value === 'cards') cardScroll = window.scrollY
  pane.value = 'words'
  await nextTick()
  window.scrollTo({ top: 0, behavior: 'instant' })
  reader.value?.focusTitle()
  reader.value?.listen()
}
async function returnToCards() {
  pane.value = 'cards'
  await nextTick()
  window.scrollTo({ top: cardScroll, behavior: 'instant' })
  cardsScreen.value?.focus({ preventScroll: true })
}
watch(() => reading.value?.sessionId, () => { pane.value = 'cards'; inspectedDraw.value = null })

// Only an official session identifier is kept in the URL. Personal content stays on the server.
watch([() => route.query.session, () => app.session?.token, restoreAttempt], async ([id, token], previous, onCleanup) => {
  if (typeof id === 'string' && String(reading.value?.sessionId) === id && token === previous?.[1]) return
  reading.value = null
  draft.value = null
  picked.value = []
  restoreError.value = ''
  restoring.value = false
  if (id === undefined) return
  if (typeof id !== 'string' || !/^[1-9]\d*$/.test(id) || !token) {
    restoreError.value = '暂时找不到这次牌面，请从个人历史重新打开。'
    return
  }
  const request = new AbortController()
  onCleanup(() => request.abort())
  restoring.value = true
  try {
    const result = await loadReading(token, id, request.signal)
    if (!request.signal.aborted) reading.value = result
  } catch (reason) {
    if (!request.signal.aborted) restoreError.value = errorMessage(reason)
  } finally {
    if (!request.signal.aborted) restoring.value = false
  }
}, { immediate: true })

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
    if (!controller.signal.aborted) {
      await router.replace({ query: { ...route.query, session: String(reading.value.sessionId) } })
    }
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
  if (!reading.value && picked.value.length && !window.confirm('返回牌阵设置会放弃本轮尚未保存的已选牌。是否返回？')) return
  draft.value = null
  picked.value = []
  reading.value = null
  roundError.value = ''
  cannotRetry.value = false
  void router.replace({ query: { ...route.query, session: undefined } })
}
</script>

<template>
  <main class="page" :class="{ 'draw-page': draft && pane === 'cards' }">
    <div v-show="pane === 'cards'" ref="cardsScreen" class="cards-screen" tabindex="-1">
    <p v-if="restoring" role="status">正在找回这次牌面与月下心语…</p>
    <section v-else-if="restoreError" class="result-heartword">
      <p class="error" role="alert">{{ restoreError }}</p>
      <div class="actions">
        <button class="secondary" type="button" @click="restoreAttempt++">重新读取</button>
        <button class="secondary" type="button" @click="backToSetup">回到月下</button>
      </div>
    </section>
    <section v-else-if="draft" class="reading-journey">
    <OrbitDraw :draft="draft" :picked="picked" :reading="reading" :saving="drawing"
      :save-error="roundError" :cannot-retry="cannotRetry"
      @pick="pick" @retry="finish" @back="backToSetup">
      <template #result>
        <div v-if="reading" class="result-heartword">
          <button class="primary listen-button" type="button" @click="openWords">聆听牌语</button>
        </div>
      </template>
    </OrbitDraw>
    </section>

    <section v-else-if="reading" class="restored-result">
      <button class="text-entry" type="button" @click="backToSetup">‹ 返回牌阵设置</button>
      <header class="page-heading">
        <p class="eyebrow">☾ 留在月光里的这一刻</p>
        <h1>{{ reading.spreadNameZh }}</h1>
        <p v-if="reading.question" class="reading-question">{{ reading.question }}</p>
      </header>
      <ReadingCards :reading="reading" inspect-only @inspect="order => inspectedDraw = reading?.draws.find(draw => draw.positionOrder === order) ?? null" />
      <button class="primary listen-button" type="button" @click="openWords">聆听牌语</button>
      <div class="actions minor-actions">
        <button class="text-entry" type="button" @click="backToSetup">再抽一轮</button>
        <RouterLink class="text-entry" :to="{ name: 'history-detail', params: { id: reading.sessionId } }">查看记录</RouterLink>
      </div>
    </section>

    <template v-else>
      <header class="page-heading">
        <p class="eyebrow">☾ JAHUI · 月下秘境</p>
        <h1>为此刻，留一束月光</h1>
        <p class="page-intro">放慢一点，从你心里的问题开始。</p>
      </header>
      <p v-if="loading" role="status">正在加载牌阵…</p>
      <template v-else-if="!spreads.length">
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <p v-else role="status">暂时没有可用牌阵。</p>
        <button class="secondary" type="button" @click="fetchSpreads">重新加载</button>
      </template>
      <form v-else class="reading-form form-stack" @submit.prevent="start">
        <fieldset>
          <legend>今夜，想怎样与自己相遇？</legend>
          <div class="spread-options">
            <label v-for="spread in spreads" :key="spread.code" class="spread-option">
              <input v-model="selected" type="radio" name="spread" :value="spread.code" :disabled="drawing" />
              <span class="spread-art" :class="{ 'spread-art-three': spread.code === 'three' }" aria-hidden="true">
                <i v-for="n in spread.code === 'three' ? 3 : 1" :key="n">☾</i>
              </span>
              <span class="spread-copy">
                <strong>{{ spread.nameZh }}</strong>
                <span class="spread-selection">{{ selected === spread.code ? '已选 · 今夜的相遇' : '轻触选择' }}</span>
                <small v-if="spread.description">{{ spread.description }}</small>
              </span>
            </label>
          </div>
        </fieldset>

        <label>
          <span>此刻，你想向牌倾诉什么？ <small>可留空</small></span>
          <textarea v-model="question" name="question" rows="4" maxlength="200" :disabled="drawing"
            placeholder="把心里的牵挂轻轻写下，或带着直觉开始。" aria-describedby="question-hint" />
          <small id="question-hint" class="field-hint">写下真实的困惑，也可以带着直觉开始。<span>{{ question.length }} / 200</span></small>
        </label>
        <label class="reversal-option">
          <span class="reversal-copy"><strong>也听听逆位的声音</strong><small id="reversal-hint">{{ allowReversed ? '已开启 · 牌面可能以正位或逆位出现' : '已关闭 · 这次只使用正位' }}</small></span>
          <input v-model="allowReversed" type="checkbox" role="switch" name="allow-reversed" aria-label="也听听逆位的声音" aria-describedby="reversal-hint" :disabled="drawing" />
          <span class="switch-track" aria-hidden="true"></span>
        </label>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button class="primary" type="submit" :disabled="drawing || !selected">
          {{ drawing ? '正在洗牌…' : '开始抽牌' }}
        </button>
        <p class="quiet-note">牌面是探索的起点，选择始终在你手中。</p>
      </form>
    </template>
    </div>
    <ReadingScreen v-if="reading" v-show="pane === 'words'" ref="reader" :reading="reading" hide-entry @back="returnToCards" />
    <CardMeaningSheet :draw="inspectedDraw" @close="inspectedDraw = null" />
  </main>
</template>

<style scoped>
.draw-page { padding: 0 .25rem 2rem; }
.result-heartword { max-width: 40rem; margin-inline: auto; padding-inline: .75rem; }
.result-saved { margin-block: 1rem; }
.reading-journey { max-width: 452px; margin-inline: auto; border-radius: 24px; background: linear-gradient(180deg, transparent 12rem, #0b1022 28rem, #10172c 100%); padding-bottom: .75rem; }
.reading-journey .result-heartword { position: relative; isolation: isolate; margin-inline: clamp(4px, 2vw, 16px); padding: .5rem 0 0; }
.reading-journey .result-heartword::before { content: ''; position: absolute; z-index: -1; pointer-events: none; top: -1.5rem; left: 0; right: 0; height: 5rem; background: radial-gradient(ellipse at 50% 55%, #899ac51a, transparent 70%), linear-gradient(180deg, #0b102200, #0b1022 48%, #10172c00); }
.reading-journey .result-heartword :deep(.interpretation) { margin-block-start: 0; }
.reading-journey .result-saved { color: #d8d9ee; padding-inline: .5rem; }
.cards-screen { outline:none; }
.listen-button { width:100%; margin-top:1rem; }
.result-heartword { animation:listen-arrives 180ms ease-out both; }
@keyframes listen-arrives { from { opacity:0; } to { opacity:1; } }
@media(prefers-reduced-motion:reduce) { .result-heartword { animation:none; } }
.text-entry { display:inline-flex; justify-content:center; align-items:center; min-height:48px; padding:.4rem .6rem; color:#f4d79b; border:0; background:transparent; text-decoration:underline; text-underline-offset:.25em; }
.minor-actions { justify-content:center; }
.reading-question { overflow-wrap:anywhere; line-height:1.8; }
</style>
