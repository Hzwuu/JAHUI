<script setup lang="ts">
import { ref } from 'vue'
import type { Draw, Reading } from '@/api/tarot'
import ReadingInterpretation from './ReadingInterpretation.vue'

defineProps<{ reading: Reading; hideEntry?: boolean }>()
const emit = defineEmits<{ back: [] }>()
const interpretation = ref<InstanceType<typeof ReadingInterpretation>>()
const title = ref<HTMLHeadingElement>()
const thumbSrc = (draw: Draw) => import.meta.env.BASE_URL + 'cards/' + encodeURIComponent(draw.card!.code) + '.jpg'
defineExpose({
  listen: () => interpretation.value?.listen(),
  focusTitle: () => title.value?.focus({ preventScroll: true }),
})
</script>

<template>
  <section class="words-screen" aria-label="月下心语阅读画面">
    <button class="reading-back" type="button" @click="emit('back')">‹ 返回牌面</button>
    <header class="words-header">
      <h1 ref="title" tabindex="-1">月下心语</h1>
      <p class="reading-question">{{ reading.question || '带着直觉，与这次牌面相遇。' }}</p>
      <ol class="reading-thumbnails" aria-label="本次牌面缩略图">
        <li v-for="draw in reading.draws" :key="draw.positionOrder">
          <img v-if="draw.card" :src="thumbSrc(draw)" :class="{ reversed: draw.orientation === 'REVERSED' }" :alt="draw.card.nameZh + (draw.orientation === 'REVERSED' ? '，逆位' : '，正位')" />
          <span>{{ draw.positionName }}</span>
        </li>
      </ol>
    </header>
    <ReadingInterpretation ref="interpretation" :key="reading.sessionId" :session-id="String(reading.sessionId)" :hide-entry="hideEntry" />
  </section>
</template>

<style scoped>
.words-screen { max-width:42rem; margin-inline:auto; padding:1rem; border:1px solid #89798e; border-radius:1rem; color:#f5efeb; background:#160f21; }
.reading-back { display:inline-flex; align-items:center; min-height:48px; padding:.4rem .6rem; color:#dcc08b; border:0; background:transparent; text-decoration:underline; text-underline-offset:.25em; }
.words-header h1 { margin:.75rem 0; color:#dcc08b; font-size:1.5rem; outline:none; }
.reading-question { overflow-wrap:anywhere; line-height:1.8; }
.reading-thumbnails { display:flex; justify-content:center; gap:1.25rem; list-style:none; padding:0; margin:1.25rem 0; }
.reading-thumbnails li { display:grid; justify-items:center; gap:.5rem; color:#c8bccd; font-size:.8125rem; }
.reading-thumbnails img { width:48px; height:80px; object-fit:contain; border-radius:4px; }
.reading-thumbnails .reversed { transform:rotate(180deg); }
.words-screen :deep(.interpretation) { --gold:#dcc08b; --surface:#21182c; --muted:#c8bccd; --line:#89798e; margin:0; padding:0; border:0; color:#f5efeb; background:transparent; }
.words-screen :deep(.interpretation-heading h2) { display:none; }
.words-screen :deep(.interpretation :is(h2,h3,h4)) { color:#dcc08b; }
.words-screen :deep(.task-label) { background:#21182c; border-color:#89798e; color:#c8bccd; }
.words-screen :deep(.interpretation-note) { color:#c8bccd; }
</style>
