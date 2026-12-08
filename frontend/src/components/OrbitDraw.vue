<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch, type ComponentPublicInstance } from 'vue'
import type { Draw, ManualDraft, Reading } from '@/api/tarot'
import { orbitCamera } from './orbitCamera'

const props = defineProps<{
  draft: ManualDraft
  picked: number[]
  reading: Reading | null
  saving: boolean
  saveError: string
  cannotRetry: boolean
}>()
const emit = defineEmits<{ pick: [index: number]; retry: []; back: [] }>()

const groupSize = 12
const group = ref(0)
const groupCount = computed(() => Math.ceil(props.draft.deckSize / groupSize))
const paused = ref(false)
const reduced = ref(false)
const arrived = ref<number[]>([])
const revealed = ref<number[]>([])
const active = ref<number | null>(null)
const enlarged = ref<number | null>(null)
const room = ref<HTMLElement>()
const field = ref<HTMLElement>()
const track = ref<HTMLElement>()
const orbit = ref<HTMLElement>()
const slotButtons: (HTMLButtonElement | undefined)[] = []
const cardButtons: (HTMLButtonElement | undefined)[] = []
const shadows: (HTMLElement | undefined)[] = []
const taken = new Set<number>()
const flights = new Map<HTMLElement, { animation: Animation; timeout: number }>()
const detailId = 'moon-tarot-card-detail'
let observer: ResizeObserver | undefined
let media: MediaQueryList | undefined
let camera: ReturnType<typeof orbitCamera> | undefined
let frame = 0
let lastTime = 0
let phase = 1 / 24
let pressed = false
let mounted = false

const picking = computed(() => props.picked.length < props.draft.positions.length)
const canReveal = computed(() => !!props.reading && arrived.value.length === props.draft.positions.length)
const allRevealed = computed(() => revealed.value.length === props.draft.positions.length)
const activeDraw = computed(() => active.value === null ? undefined : props.reading?.draws[active.value])
const status = computed(() => {
  if (allRevealed.value) return '点牌图放大并查看牌义。'
  if (canReveal.value) return '点牌翻开，再点牌图可放大。'
  if (picking.value) return `环上任选 · 已选 ${props.picked.length} / ${props.draft.positions.length}`
  return props.saveError ? '牌已选好' : '正在保存本次抽牌…'
})
function bind<T extends HTMLElement>(list: (T | undefined)[], index: number, element: Element | ComponentPublicInstance | null) {
  list[index] = element instanceof HTMLElement ? element as T : undefined
}
const cardSrc = (draw: Draw) => draw.card
  ? import.meta.env.BASE_URL + 'cards/' + encodeURIComponent(draw.card.code) + '.jpg'
  : undefined
const orientationText = (draw: Draw) => draw.orientation === 'REVERSED' ? '逆位' : '正位'
const inGroup = (index: number) => Math.floor(index / groupSize) === group.value && !props.picked.includes(index)

function paint() {
  if (!camera) return
  const first = group.value * groupSize
  const count = Math.min(groupSize, props.draft.deckSize - first)
  for (let offset = 0; offset < count; offset++) {
    const index = first + offset
    const button = cardButtons[index]
    const shadow = shadows[index]
    if (!button || !shadow || taken.has(index)) continue
    const pose = camera.pose(phase + offset / count)
    button.style.transform = pose.card
    button.style.zIndex = String(pose.depth)
    button.style.setProperty('--tap-pad', pose.tapPad)
    button.style.setProperty('--shine-x', pose.shineX)
    button.style.setProperty('--shine-opacity', pose.shineOpacity)
    shadow.style.transform = pose.shadow
  }
}

function resize() {
  if (!field.value || !track.value || !field.value.clientWidth) return
  camera = orbitCamera(field.value.clientWidth, field.value.clientHeight)
  track.value.style.transform = camera.track
  paint()
}

function tick(now: number) {
  const elapsed = lastTime ? Math.min(now - lastTime, 50) : 0
  lastTime = now
  phase = (phase + elapsed / 26_000) % 1
  paint()
  frame = requestAnimationFrame(tick)
}

function stop() {
  cancelAnimationFrame(frame)
  frame = 0
  lastTime = 0
}

function play() {
  if (!mounted || frame || !picking.value || paused.value || reduced.value || pressed || document.hidden) return
  const focused = document.activeElement
  if (focused && orbit.value?.contains(focused) && focused.matches(':focus-visible')) return
  frame = requestAnimationFrame(tick)
}

function togglePause() {
  paused.value = !paused.value
  if (paused.value) stop()
  else play()
}

function motionPreference() {
  reduced.value = media?.matches ?? false
  if (reduced.value) stop()
  else play()
}

function onVisibility() {
  if (document.hidden) stop()
  else play()
}

function release() {
  pressed = false
  play()
}

function hold(event: PointerEvent) {
  if (!(event.target instanceof Element) || !event.target.closest('.orbit-card:not(:disabled)')) return
  pressed = true
  stop()
}

function onFocus(event: FocusEvent) {
  if (event.target instanceof Element && event.target.matches(':focus-visible')) stop()
}

function endFocus() {
  queueMicrotask(play)
}

function changeGroup(delta: number) {
  group.value = (group.value + delta + groupCount.value) % groupCount.value
  paint()
}

function fly(index: number, from: DOMRect | undefined) {
  const to = slotButtons[index]?.getBoundingClientRect()
  const host = room.value
  const land = () => { arrived.value = [...arrived.value, index] }
  if (!host || !from || !to || reduced.value || typeof host.animate !== 'function') {
    land()
    return
  }
  const bounds = host.getBoundingClientRect()
  const card = document.createElement('span')
  card.className = 'flight back-art'
  card.setAttribute('aria-hidden', 'true')
  Object.assign(card.style, {
    left: (from.left - bounds.left - host.clientLeft) + 'px',
    top: (from.top - bounds.top - host.clientTop) + 'px',
    width: from.width + 'px',
    height: from.height + 'px',
  })
  host.append(card)
  const x = to.left - from.left
  const y = to.top - from.top
  const animation = card.animate([
    { transform: 'translate(0,0)' },
    { transform: `translate(${x * .56}px,${y * .49 - 22}px) rotateY(-21deg)`, offset: .48 },
    { transform: `translate(${x}px,${y}px) scale(${to.width / from.width},${to.height / from.height})` },
  ], { duration: 520, easing: 'cubic-bezier(.21,.72,.26,1)', fill: 'both' })
  const finish = () => {
    const flight = flights.get(card)
    if (!flight) return
    flights.delete(card)
    clearTimeout(flight.timeout)
    card.remove()
    land()
  }
  flights.set(card, { animation, timeout: window.setTimeout(finish, 740) })
  animation.finished.then(finish, finish)
}

function choose(index: number) {
  if (!picking.value || taken.has(index) || taken.size >= props.draft.positions.length) return
  const order = taken.size
  taken.add(index)
  fly(order, cardButtons[index]?.getBoundingClientRect())
  emit('pick', index)
}

function tapSlot(index: number) {
  if (!canReveal.value) return
  active.value = index
  if (!revealed.value.includes(index)) {
    revealed.value = [...revealed.value, index]
    enlarged.value = null
    return
  }
  if (activeDraw.value?.card) enlarged.value = enlarged.value === index ? null : index
}

function closeDetail() {
  const index = enlarged.value
  enlarged.value = null
  if (index !== null) slotButtons[index]?.focus({ preventScroll: true })
}

watch(picking, value => { if (!value) stop() })

onMounted(() => {
  mounted = true
  media = matchMedia('(prefers-reduced-motion: reduce)')
  media.addEventListener('change', motionPreference)
  if (field.value && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(resize)
    observer.observe(field.value)
  }
  window.addEventListener('resize', resize)
  window.addEventListener('pointerup', release)
  window.addEventListener('pointercancel', release)
  window.addEventListener('blur', release)
  document.addEventListener('visibilitychange', onVisibility)
  resize()
  motionPreference()
})

onBeforeUnmount(() => {
  mounted = false
  stop()
  for (const [card, { animation, timeout }] of flights) {
    clearTimeout(timeout)
    card.remove()
    animation.cancel()
  }
  flights.clear()
  observer?.disconnect()
  media?.removeEventListener('change', motionPreference)
  window.removeEventListener('resize', resize)
  window.removeEventListener('pointerup', release)
  window.removeEventListener('pointercancel', release)
  window.removeEventListener('blur', release)
  document.removeEventListener('visibilitychange', onVisibility)
})
</script>

<template>
  <section class="orbit-draw" aria-label="月下抽牌">
    <div ref="room" class="room" :data-phase="canReveal ? 'reveal' : picking ? 'picking' : 'settling'">
      <header>
        <span class="brand">☾ JAHUI</span>
        <span class="spread">{{ draft.positions.length === 1 ? '单张牌阵' : '三张牌阵' }}</span>
      </header>
      <h1>月下抽牌</h1>
      <p v-if="reading?.question && canReveal" class="reading-question">{{ reading.question }}</p>
      <div class="info">
        <p class="status" role="status">{{ status }}</p>
        <span v-if="picking" class="group-count" aria-live="polite">第 {{ group + 1 }} / {{ groupCount }} 组</span>
      </div>
      <div v-show="!canReveal" ref="field" class="field">
        <div ref="track" class="track" aria-hidden="true"></div>
        <div class="shadow-layer" aria-hidden="true">
          <span v-for="n in draft.deckSize" v-show="inGroup(n - 1)" :key="n"
            :ref="el => bind(shadows, n - 1, el)" class="cast-shadow"></span>
        </div>
        <div ref="orbit" class="orbit" role="group" aria-label="环上任意牌背均可点选"
          @pointerdown="hold" @focusin="onFocus" @focusout="endFocus">
          <button v-for="n in draft.deckSize" v-show="inGroup(n - 1)" :key="n" type="button"
            :ref="el => bind(cardButtons, n - 1, el)" class="orbit-card"
            :aria-label="'抽取第 ' + n + ' 张牌'" :disabled="!picking" @click="choose(n - 1)">
            <span class="orbit-face back-art" aria-hidden="true"></span>
          </button>
        </div>
      </div>
      <div v-if="!canReveal" class="actions controls">
        <button type="button" :disabled="!picking" @click="changeGroup(-1)">上一组</button>
        <button v-if="!reduced" type="button" :disabled="!picking" @click="togglePause">{{ paused ? '继续转动' : '暂停转动' }}</button>
        <button type="button" :disabled="!picking" @click="changeGroup(1)">下一组</button>
      </div>
      <ol class="slots" :class="{ single: draft.positions.length === 1 }" aria-label="所选牌">
        <li v-for="(position, index) in draft.positions" :key="index">
          <span class="position">{{ position }}</span>
          <button :ref="el => bind(slotButtons, index, el)" type="button" class="slot"
            :disabled="!canReveal"
            :class="{ filled: arrived.includes(index), revealed: revealed.includes(index) }"
            :aria-label="revealed.includes(index) ? (reading?.draws[index]?.card ? '放大' + position + '牌面：' + reading.draws[index]?.card?.nameZh : position + '牌面暂不可用') : '翻开' + position + '的牌'"
            :aria-controls="revealed.includes(index) && reading?.draws[index]?.card ? detailId : undefined"
            :aria-expanded="revealed.includes(index) && reading?.draws[index]?.card ? enlarged === index : undefined"
            @click="tapSlot(index)">
            <span class="slot-outline" aria-hidden="true">✧</span>
            <span class="slot-turn">
              <span class="slot-back back-art" aria-hidden="true"></span>
              <span class="slot-face" :aria-hidden="!revealed.includes(index)">
                <img v-if="revealed.includes(index) && reading?.draws[index]?.card"
                  :src="cardSrc(reading.draws[index]!)" :alt="reading.draws[index]?.card?.nameZh ?? ''"
                  :class="{ reversed: reading.draws[index]?.orientation === 'REVERSED' }" draggable="false" />
              </span>
            </span>
          </button>
          <span v-if="revealed.includes(index)" class="name">{{ reading?.draws[index]?.card?.nameZh ?? '牌面暂不可用' }}</span>
        </li>
      </ol>
      <section v-if="activeDraw" class="meaning" aria-label="所选牌的牌义">
        <div aria-live="polite">
          <strong>{{ activeDraw.positionName }} · {{ activeDraw.card?.nameZh ?? '牌面暂不可用' }} · {{ orientationText(activeDraw) }}</strong>
          <p>{{ activeDraw.meaning ?? '这张牌暂缺基础牌义。' }}</p>
        </div>
        <div :id="detailId" v-show="enlarged !== null" class="detail">
          <img v-if="enlarged !== null && activeDraw.card" :src="cardSrc(activeDraw)"
            :alt="activeDraw.card.nameZh + '，' + orientationText(activeDraw)"
            :class="{ reversed: activeDraw.orientation === 'REVERSED' }" draggable="false" />
          <button class="detail-close" type="button" @click="closeDetail">收起大图</button>
        </div>
      </section>
      <p v-if="saveError" class="error save-error" role="alert">{{ saveError }}</p>
      <div v-if="saveError || picking || allRevealed" class="actions round-actions">
        <button v-if="saveError && !cannotRetry" type="button" :disabled="saving" @click="emit('retry')">重试保存</button>
        <button type="button" :disabled="saving" @click="emit('back')">{{ allRevealed ? '再抽一轮' : '返回设置' }}</button>
        <RouterLink v-if="allRevealed && reading" class="history-link"
          :to="{ name: 'history-detail', params: { id: reading.sessionId } }">查看已保存记录</RouterLink>
      </div>
    </div>
  </section>
</template>

<style src="./OrbitDraw.css"></style>
