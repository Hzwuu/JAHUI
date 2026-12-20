<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type ComponentPublicInstance } from 'vue'
import type { Draw, ManualDraft, Reading } from '@/api/tarot'
import BrandMoon from './BrandMoon.vue'
import CardMeaningSheet from './CardMeaningSheet.vue'
import { MOON_INTRO_MS, MOON_GUARD_MS, MOON_BROWSE_MS, remainingSlots, relativeSlot, nextCenter, gestureAxis, dragFrame, releaseStep, introShift, windowPose } from './moonWindow'

const props = defineProps<{ draft: ManualDraft; picked: number[]; reading: Reading | null; saving: boolean; saveError: string; cannotRetry: boolean }>()
const emit = defineEmits<{ pick: [index: number]; retry: []; back: [] }>()
const reduced = ref(false)
const entering = ref(true)
const browsing = ref(false)
const dragging = ref(false)
const localPicked = ref<number[]>([...props.picked])
const center = ref(1)
const arrived = ref<number[]>([])
const revealed = ref<number[]>([])
const resultReady = ref(false)
let entryTimer: ReturnType<typeof setTimeout> | undefined
let lastFlip = -1
function onFlipEnd(index: number, event: TransitionEvent) {
  if (event.propertyName !== 'transform' || index !== lastFlip || !allRevealed.value) return
  clearTimeout(entryTimer)
  entryTimer = setTimeout(() => { resultReady.value = true }, 500)
}
const active = ref<number | null>(null)
const room = ref<HTMLElement>()
const field = ref<HTMLElement>()
const slotButtons: (HTMLButtonElement | undefined)[] = []
const cardButtons: (HTMLButtonElement | undefined)[] = []
const flights = new Map<HTMLElement, { animation: Animation; timeout: number }>()
const detailId = 'moon-tarot-card-detail'
const available = computed(() => remainingSlots(props.draft.deckSize, localPicked.value))
const picking = computed(() => localPicked.value.length < props.draft.positions.length)
const ready = computed(() => picking.value && !entering.value && !browsing.value && !dragging.value && !props.saving)
const canReveal = computed(() => !!props.reading && arrived.value.length === props.draft.positions.length)
const allRevealed = computed(() => revealed.value.length === props.draft.positions.length)
const activeDraw = computed(() => active.value === null ? undefined : props.reading?.draws[active.value])
const status = computed(() => {
  if (allRevealed.value) return '点牌查看牌义，或聆听这次牌语。'
  if (canReveal.value) return '点牌翻开；已翻开的牌可点看牌义。'
  if (entering.value) return '月牙初现，牌正沿着月光缓缓而来…'
  if (picking.value) return `已选 ${localPicked.value.length} / ${props.draft.positions.length} · ${localPicked.value.length ? '已放入' + props.draft.positions[localPicked.value.length - 1] + '，下一张是' : '下一张是'}${props.draft.positions[localPicked.value.length]}`
  return props.saveError ? '牌已选好，请重试保存。' : '牌已选好，正在保存…'
})
let observer: ResizeObserver | undefined
let media: MediaQueryList | undefined
let frame = 0
let guard = 0
let entranceStarted = 0
let mounted = false
let shift = 6
let motion = 0
type Gesture = { id: number; x: number; y: number; at: number; dx: number; axis: ReturnType<typeof gestureAxis>; skipped: boolean; startMotion: number; crossed: number; step: number; interrupted: boolean }
let gesture: Gesture | undefined
let consumeClick = false
let width = 300
function bind<T extends HTMLElement>(list: (T | undefined)[], index: number, element: Element | ComponentPublicInstance | null) {
  list[index] = element instanceof HTMLElement ? element as T : undefined
}
const cardSrc = (draw: Draw) => draw.card ? import.meta.env.BASE_URL + 'cards/' + encodeURIComponent(draw.card.code) + '.jpg' : undefined
const offset = (index: number) => relativeSlot(index, available.value, center.value)
const selectable = (index: number) => ready.value && Math.abs(offset(index)) <= 1
function paint() {
  if (!field.value) return
  width = field.value.clientWidth || width
  const size = windowPose(0, width).cardWidth
  field.value.style.setProperty('--window-card-width', `${size}px`)
  for (let index = 0; index < props.draft.deckSize; index++) {
    const card = cardButtons[index]
    if (!card) continue
    const originalOffset = offset(index)
    const place = originalOffset + motion - shift
    const visible = Number.isFinite(place) && Math.abs(place) < 2.55 && (!entering.value || Math.abs(originalOffset) <= 2)
    card.style.display = visible ? 'block' : 'none'
    if (!visible) continue
    const pose = windowPose(place, width)
    card.style.transform = pose.transform
    card.style.opacity = String(pose.opacity)
    card.style.zIndex = String(pose.depth)
    card.style.setProperty('--shine-x', `${place * 14}%`)
    card.style.setProperty('--shine-opacity', String(Math.abs(place) <= 1 ? .25 : .1))
  }
  field.value.style.setProperty('--moon-opacity', entering.value ? String(Math.min(1, Math.max(0, shift / 1.5))) : '0')
}
function stopFrame() { cancelAnimationFrame(frame); frame = 0 }
function finishEntrance() {
  if (!entering.value) return
  stopFrame(); clearTimeout(guard); guard = 0
  shift = 0; entering.value = false
  paint()
}
function entranceTick(now: number) {
  if (!mounted || !entering.value) return
  const elapsed = now - entranceStarted
  shift = introShift(elapsed); paint()
  if (elapsed >= MOON_INTRO_MS) finishEntrance()
  else frame = requestAnimationFrame(entranceTick)
}
function settleImmediately() {
  stopFrame(); motion = 0; browsing.value = false; dragging.value = false; gesture = undefined; paint()
}
function settle(delta: number) {
  stopFrame()
  const start = motion
  const target = -delta
  dragging.value = false
  if (reduced.value || Math.abs(start - target) < .001) { center.value = nextCenter(available.value, center.value, delta); motion = 0; browsing.value = false; paint(); return }
  browsing.value = true
  const began = performance.now()
  const tick = (now: number) => {
    if (!mounted) return
    const progress = Math.min(1, (now - began) / MOON_BROWSE_MS)
    motion = start + (target - start) * (1 - (1 - progress) ** 3)
    paint()
    if (progress < 1) frame = requestAnimationFrame(tick)
    else { center.value = nextCenter(available.value, center.value, delta); motion = 0; browsing.value = false; frame = 0; paint() }
  }
  frame = requestAnimationFrame(tick)
}
function browse(delta: number) {
  if (!picking.value || entering.value || browsing.value || dragging.value || props.saving) return
  settle(Math.sign(delta))
}
function snapBack() {
  if (!motion && !browsing.value && !dragging.value) { paint(); return }
  settle(0)
}
function moveWithFinger(g: Gesture, dx: number) {
  const position = dragFrame(g.startMotion, dx, g.step)
  center.value = nextCenter(available.value, center.value, position.crossed - g.crossed)
  g.crossed = position.crossed; g.dx = dx; motion = position.motion
  paint()
}
function pointerDown(event: PointerEvent) {
  if (!event.isPrimary || (event.pointerType === 'mouse' && event.button !== 0)) return
  consumeClick = false
  if (entering.value) {
    finishEntrance(); consumeClick = true
    gesture = { id: event.pointerId, x: event.clientX, y: event.clientY, dx: 0, at: performance.now(), axis: 'pending', skipped: true, startMotion: 0, crossed: 0, step: windowPose(0, width).step, interrupted: false }
    return
  }
  if (!picking.value || props.saving) { consumeClick = true; return }
  const interrupted = browsing.value
  stopFrame(); browsing.value = false
  consumeClick = interrupted
  gesture = { id: event.pointerId, x: event.clientX, y: event.clientY, dx: 0, at: performance.now(), axis: 'pending', skipped: false, startMotion: motion, crossed: 0, step: windowPose(0, width).step, interrupted }
}
function pointerMove(event: PointerEvent) {
  const g = gesture
  if (!g || g.id !== event.pointerId || g.skipped) return
  const dx = event.clientX - g.x, dy = event.clientY - g.y
  g.dx = dx
  if (g.axis === 'pending') g.axis = gestureAxis(dx, dy)
  if (g.axis === 'vertical') { consumeClick = true; return }
  if (g.axis === 'horizontal') {
    consumeClick = true; dragging.value = true
    if (event.cancelable) event.preventDefault()
    try { field.value?.setPointerCapture(event.pointerId) } catch { /* Pointer may already have been cancelled by native scrolling. */ }
    moveWithFinger(g, dx)
  }
}
function pointerUp(event: PointerEvent) {
  const g = gesture
  if (!g || g.id !== event.pointerId) return
  gesture = undefined
  if (g.skipped) { consumeClick = true; return }
  const dx = event.clientX - g.x, dy = event.clientY - g.y
  if (g.axis === 'pending') g.axis = gestureAxis(dx, dy)
  if (g.axis === 'horizontal') {
    consumeClick = true; dragging.value = false
    moveWithFinger(g, dx)
    settle(releaseStep(motion))
  } else if (g.axis === 'vertical' || g.interrupted || performance.now() - g.at > 550) {
    consumeClick = true
    if (g.interrupted) settle(releaseStep(motion))
  }
}
function pointerCancel() { consumeClick = true; gesture = undefined; snapBack() }
function keyboard(event: KeyboardEvent) {
  if (!['ArrowLeft', 'ArrowRight'].includes(event.key)) return
  event.preventDefault()
  if (entering.value) { finishEntrance(); return }
  field.value?.focus({ preventScroll: true })
  browse(event.key === 'ArrowRight' ? 1 : -1)
}
function fly(index: number, from: DOMRect | undefined) {
  const to = slotButtons[index]?.getBoundingClientRect(), host = room.value
  const land = () => { if (!arrived.value.includes(index)) arrived.value = [...arrived.value, index] }
  if (!host || !from || !to || reduced.value || typeof host.animate !== 'function') { land(); return }
  const bounds = host.getBoundingClientRect(), card = document.createElement('span')
  card.className = 'flight back-art'; card.setAttribute('aria-hidden', 'true')
  const check = document.createElement('span'); check.className = 'flight-check'; check.textContent = '✓'; card.append(check)
  Object.assign(card.style, { left: (from.left - bounds.left - host.clientLeft) + 'px', top: (from.top - bounds.top - host.clientTop) + 'px', width: from.width + 'px', height: from.height + 'px' })
  host.append(card)
  const x = to.left - from.left, y = to.top - from.top
  const animation = card.animate([{ transform: 'translate(0,0)' }, { transform: `translate(${x * .56}px,${y * .49 - 12}px) rotateY(-12deg)`, offset: .48 }, { transform: `translate(${x}px,${y}px) scale(${to.width / from.width},${to.height / from.height})` }], { duration: 380, easing: 'cubic-bezier(.21,.72,.26,1)', fill: 'both' })
  const finish = () => { const flight = flights.get(card); if (!flight) return; flights.delete(card); clearTimeout(flight.timeout); card.remove(); land() }
  flights.set(card, { animation, timeout: window.setTimeout(finish, 580) }); animation.finished.then(finish, finish)
}
function choose(index: number, event: MouseEvent) {
  if (entering.value) { finishEntrance(); return }
  const pointerActivation = event.detail !== 0 || ('pointerType' in event && !!event.pointerType)
  if ((pointerActivation && consumeClick) || !selectable(index) || localPicked.value.includes(index)) return
  const from = cardButtons[index]?.getBoundingClientRect(), order = localPicked.value.length
  const next = nextCenter(available.value, center.value, index === center.value ? 1 : 0)
  localPicked.value = [...localPicked.value, index]
  center.value = available.value.includes(next) ? next : available.value[0] ?? center.value
  fly(order, from); emit('pick', index)
  void nextTick(paint)
}
function tapSlot(index: number) {
  if (!canReveal.value) return
  if (!revealed.value.includes(index)) {
    revealed.value = [...revealed.value, index]
    if (allRevealed.value) {
      lastFlip = index
      void nextTick(() => {
        const turn = slotButtons[index]?.querySelector('.slot-turn')
        const duration = turn ? Math.max(...getComputedStyle(turn).transitionDuration.split(',').map(value => parseFloat(value) * (value.trim().endsWith('ms') ? 1 : 1000))) : 0
        clearTimeout(entryTimer)
        entryTimer = setTimeout(() => { resultReady.value = true }, duration + 600)
      })
    }
    return
  }
  active.value = index
}
function closeDetail() { const index = active.value; active.value = null; if (index !== null) slotButtons[index]?.focus({ preventScroll: true }) }
function onVisibility() { if (document.hidden) { finishEntrance(); settleImmediately() } else if (entering.value && performance.now() - entranceStarted >= MOON_GUARD_MS) finishEntrance() }
function motionPreference() { reduced.value = media?.matches ?? false; if (reduced.value) { finishEntrance(); settleImmediately() } }
watch(() => props.picked, picked => { for (const index of picked) if (!localPicked.value.includes(index)) localPicked.value = [...localPicked.value, index]; void nextTick(paint) })
watch(picking, value => { if (!value) { finishEntrance(); settleImmediately() } })
onMounted(() => {
  mounted = true
  center.value = available.value[1] ?? available.value[0] ?? 0
  media = matchMedia('(prefers-reduced-motion: reduce)'); reduced.value = media.matches
  media.addEventListener('change', motionPreference)
  observer = typeof ResizeObserver !== 'undefined' ? new ResizeObserver(paint) : undefined
  if (field.value) observer?.observe(field.value)
  window.addEventListener('resize', paint); window.addEventListener('pageshow', onVisibility); window.addEventListener('blur', pointerCancel)
  document.addEventListener('visibilitychange', onVisibility)
  entranceStarted = performance.now()
  if (reduced.value || document.hidden) finishEntrance()
  else { guard = window.setTimeout(finishEntrance, MOON_GUARD_MS); frame = requestAnimationFrame(entranceTick) }
  paint()
})
onBeforeUnmount(() => {
  clearTimeout(entryTimer)
  mounted = false; stopFrame(); clearTimeout(guard)
  for (const [card, { animation, timeout }] of flights) { clearTimeout(timeout); card.remove(); animation.cancel() }
  flights.clear(); observer?.disconnect(); media?.removeEventListener('change', motionPreference)
  window.removeEventListener('resize', paint); window.removeEventListener('pageshow', onVisibility); window.removeEventListener('blur', pointerCancel); document.removeEventListener('visibilitychange', onVisibility)
})
</script>

<template>
  <section class="orbit-draw" aria-label="月下抽牌">
    <div ref="room" class="room" :data-phase="canReveal ? 'reveal' : picking ? 'picking' : 'settling'">
      <button class="stage-back" type="button" :disabled="saving" @click="emit('back')">‹ 返回牌阵设置</button>
      <header>
        <span class="brand"><BrandMoon /> JAHUI</span>
        <span class="spread">{{ draft.positions.length === 1 ? '单张牌阵' : '三张牌阵' }}</span>
      </header>
      <h1>月下抽牌</h1>
      <p v-if="reading?.question && canReveal" class="reading-question">{{ reading.question }}</p>
      <div class="info">
        <p class="status" role="status" aria-live="polite">{{ status }}</p>
        <span v-if="picking && !entering" class="group-count">剩余 {{ available.length }} 张</span>
      </div>
      <div v-show="!canReveal" ref="field" class="field moon-window" tabindex="0" role="region" aria-label="列牌绕月选牌区" :class="{ entering, moving: browsing || dragging }"
        :data-state="entering ? 'opening' : browsing || dragging ? 'browsing' : 'ready'"
        @pointerdown.capture="pointerDown" @pointermove="pointerMove" @pointerup="pointerUp" @pointercancel="pointerCancel" @keydown="keyboard">
        <div class="moon-track" aria-hidden="true"></div>
        <div class="procession-moon" aria-hidden="true"><BrandMoon /></div>
        <div class="orbit" role="group" aria-label="三张候选牌窗口，左右方向键或横拨浏览，轻点完整牌背选牌">
          <button v-for="n in draft.deckSize" :key="n" type="button" :data-slot="n - 1"
            :ref="el => bind(cardButtons, n - 1, el)" class="orbit-card"
            :aria-label="'选择候选牌 ' + n + (offset(n - 1) === 0 ? '，当前居中' : '')"
            :aria-hidden="entering || Math.abs(offset(n - 1)) > 1"
            :tabindex="selectable(n - 1) ? 0 : -1" :disabled="!selectable(n - 1)" @click="choose(n - 1, $event)">
            <span class="orbit-face back-art" aria-hidden="true"></span>
          </button>
        </div>
      </div>
      <div v-if="!canReveal && picking" class="window-toolbar">
        <button v-if="entering" type="button" class="skip-procession" @click.stop="finishEntrance">跳过开场 · 直接选牌</button>
        <template v-else>
          <button class="browse-step" type="button" aria-label="向前浏览候选牌" :disabled="!ready" @click="browse(-1)">
            <svg class="browse-chevron" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d="M15.5 5 8.5 12 15.5 19" /></svg>
          </button>
          <p class="draw-hint">拨一拨，看看其他牌<br><span>停稳后，轻点任意完整牌背</span></p>
          <button class="browse-step" type="button" aria-label="向后浏览候选牌" :disabled="!ready" @click="browse(1)">
            <svg class="browse-chevron is-next" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d="M15.5 5 8.5 12 15.5 19" /></svg>
          </button>
        </template>
      </div>
      <ol class="slots" :class="{ single: draft.positions.length === 1 }" aria-label="所选牌">
        <li v-for="(position, index) in draft.positions" :key="index">
          <span class="position">{{ position }}</span>
          <button :ref="el => bind(slotButtons, index, el)" type="button" class="slot"
            :disabled="!canReveal"
            :class="{ filled: arrived.includes(index), revealed: revealed.includes(index) }"
            :aria-label="revealed.includes(index) ? (reading?.draws[index]?.card ? '查看' + position + '牌义：' + reading.draws[index]?.card?.nameZh : position + '牌面暂不可用') : '翻开' + position + '的牌'"
            :aria-controls="revealed.includes(index) && reading?.draws[index]?.card ? detailId : undefined"
            :aria-expanded="revealed.includes(index) && reading?.draws[index]?.card ? active === index : undefined"
            @click="tapSlot(index)">
            <span class="slot-outline" aria-hidden="true">✧</span>
            <span class="slot-turn" @transitionend="onFlipEnd(index, $event)">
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
      <slot v-if="resultReady && reading" name="result" />
      <p v-if="saveError" class="error save-error" role="alert">{{ saveError }}</p>
      <div v-if="saveError || allRevealed" class="actions round-actions">
        <button v-if="saveError && !cannotRetry" type="button" :disabled="saving" @click="emit('retry')">重试保存</button>
        <button v-if="allRevealed" type="button" class="round-link" :disabled="saving" @click="emit('back')">再抽一轮</button>
        <RouterLink v-if="allRevealed && reading" class="history-link round-link"
          :to="{ name: 'history-detail', params: { id: reading.sessionId } }">查看记录</RouterLink>
      </div>
    </div>
  </section>
  <CardMeaningSheet :id="detailId" :draw="activeDraw ?? null" @close="closeDetail" />
</template>

<style src="./OrbitDraw.css"></style>
