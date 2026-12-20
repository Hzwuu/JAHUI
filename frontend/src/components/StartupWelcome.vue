<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import BrandMoon from './BrandMoon.vue'

defineOptions({ name: 'StartupWelcome' })
defineProps<{ reduced: boolean }>()
const emit = defineEmits<{ finish: [] }>()
const layer = ref<HTMLElement | null>(null)
const skip = ref<HTMLButtonElement | null>(null)
const letters = [
  { text: '你', delay: 240 }, { text: '好', delay: 630 }, { text: '，', delay: 1020 },
  { text: '嘉', delay: 1570 }, { text: '卉', delay: 1960 },
]
let previousFocus: HTMLElement | null = null

onMounted(() => {
  previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
  layer.value?.focus({ preventScroll: true })
})
onBeforeUnmount(() => {
  const shouldRestore = layer.value?.contains(document.activeElement)
  // Wait until the root has also removed inert from the underlying application.
  queueMicrotask(() => {
    if (shouldRestore && previousFocus?.isConnected) {
      try { previousFocus.focus({ preventScroll: true }) } catch { /* Welcome must never hold focus. */ }
    }
  })
})

function keyboard(event: KeyboardEvent) {
  if (event.key === 'Escape') emit('finish')
  if (event.key === 'Tab') { event.preventDefault(); skip.value?.focus() }
}
</script>

<template>
  <section ref="layer" class="startup-welcome" :class="{ 'welcome-reduced': reduced }"
    role="dialog" aria-modal="true" aria-labelledby="welcome-greeting" aria-describedby="welcome-subtitle" tabindex="-1" @keydown="keyboard">
    <button ref="skip" class="welcome-skip" type="button" @click="emit('finish')">跳过</button>
    <div class="welcome-center">
      <div class="welcome-moon" aria-hidden="true">
        <BrandMoon />
        <svg class="welcome-star" viewBox="0 0 12 12" focusable="false"><path d="M6 1L7.3 4.7L11 6L7.3 7.3L6 11L4.7 7.3L1 6L4.7 4.7Z" /></svg>
      </div>
      <h1 id="welcome-greeting" class="welcome-greeting">
        <span class="welcome-accessible">你好，嘉卉</span>
        <span class="welcome-letters" aria-hidden="true"><span v-for="letter in letters" :key="letter.text"
          :style="{ '--letter-delay': letter.delay + 'ms' }">{{ letter.text }}</span></span>
      </h1>
      <p id="welcome-subtitle" class="welcome-subtitle">今天也有一份温柔在等你</p>
    </div>
    <p class="welcome-brand" aria-hidden="true">JAHUI</p>
  </section>
</template>

<style scoped>
@font-face {
  font-family: 'JAHUI Greeting';
  src: url('../assets/fonts/jahui-greeting-light.woff2') format('woff2');
  font-weight: 300; font-style: normal; font-display: swap;
}
.startup-welcome {
  --font-welcome: 'JAHUI Greeting', 'Kaiti SC', KaiTi, STKaiti, 'Songti SC', 'Noto Serif CJK SC', SimSun, serif;
  position: fixed; inset: 0; z-index: 10000;
  box-sizing: border-box; height: 100vh; height: 100dvh; overflow: auto;
  display: flex; flex-direction: column; align-items: center;
  padding: max(1rem, env(safe-area-inset-top, 0px)) max(1.25rem, env(safe-area-inset-right, 0px)) max(1.5rem, env(safe-area-inset-bottom, 0px)) max(1.25rem, env(safe-area-inset-left, 0px));
  background: radial-gradient(ellipse at 50% 42%, #dcc08b0b, transparent 55%), #160f21;
  color: #dcc08b; outline: none;
  animation: welcome-layer 4100ms linear both;
}
.welcome-center { flex: 1; width: 100%; min-height: 220px; display: flex; flex-direction: column; align-items: center; justify-content: center; padding-bottom: clamp(1rem, 8vh, 5rem); }
.welcome-moon { position: relative; display: grid; place-items: center; width: 72px; height: 72px; flex-shrink: 0; margin-bottom: 1.6rem; }
.welcome-moon :deep(.brand-moon) { font-size: 4.5rem; }
.welcome-star { position: absolute; top: 3px; right: -2px; width: 12px; height: 12px; stroke: currentColor; stroke-width: .8; fill: #dcc08b08; opacity: .36; }
.welcome-greeting, .welcome-subtitle {   font-synthesis: none; }
.welcome-greeting { margin: 0;   }
.welcome-letters { display: flex; column-gap: .06em; width: 5.24em; min-height: 1.45em; white-space: nowrap; }
.welcome-letters > span { display: inline-block; width: 1em; flex-shrink: 0; text-align: center; opacity: 0; animation: welcome-letter 320ms ease-out var(--letter-delay) both; }
.welcome-subtitle { width: 100%; max-width: 26rem; min-height: 1.9em; margin: .8rem 0 0; color: #c8bccd; text-align: center; opacity: 0; animation: welcome-letter 400ms ease-out 2440ms both; }
.welcome-accessible { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.welcome-skip { align-self: flex-end; min-width: 64px; min-height: 48px; padding: .6rem .75rem; border: 1px solid transparent; border-radius: 1rem; color: #c8bccd; background: transparent; font: inherit; font-size: 14px; }
.welcome-skip:focus-visible { outline: 2px solid #dcc08b; outline-offset: 2px; }
.welcome-brand { margin: 0; padding-top: 1rem; font: 14px/1.5 Georgia,serif; letter-spacing: .3em; color: #b2a2be; }
.welcome-reduced, .welcome-reduced .welcome-letters > span, .welcome-reduced .welcome-subtitle { animation: none; opacity: 1; }
@keyframes welcome-layer { 0% { opacity: 0; } 6.829268%, 92.682927% { opacity: 1; } 100% { opacity: 0; } }
@keyframes welcome-letter { from { opacity: 0; } to { opacity: 1; } }
@media (max-width: 350px) { .welcome-greeting {  } .welcome-subtitle {  } }
@media (prefers-reduced-motion: reduce) { .startup-welcome, .welcome-letters > span, .welcome-subtitle { animation: none; opacity: 1; } }
</style>
