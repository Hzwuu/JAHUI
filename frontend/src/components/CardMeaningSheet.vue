<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'
import type { Draw } from '@/api/tarot'

const props = defineProps<{ draw: Draw | null }>()
const emit = defineEmits<{ close: [] }>()
const dialog = ref<HTMLDialogElement>()
const enlarged = ref(false)
const titleId = useId()
let opener: HTMLElement | null = null
const image = computed(() => props.draw?.card ? import.meta.env.BASE_URL + 'cards/' + encodeURIComponent(props.draw.card.code) + '.jpg' : '')
function close() { dialog.value?.close(); emit('close') }
function closed() { enlarged.value = false; opener?.focus({ preventScroll: true }); emit('close') }
watch(() => props.draw, async draw => {
  enlarged.value = false
  if (!draw) { dialog.value?.close(); return }
  opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
  await nextTick()
  if (props.draw && dialog.value && !dialog.value.open) dialog.value.showModal()
})
onBeforeUnmount(() => dialog.value?.close())
</script>

<template>
  <dialog ref="dialog" class="card-meaning-sheet" :aria-labelledby="titleId" @close="closed" @click.self="close">
    <div v-if="draw" class="sheet-content">
      <header>
        <div>
          <p class="sheet-position">{{ draw.positionName }}</p>
          <h2 :id="titleId">{{ draw.card?.nameZh ?? '牌面暂不可用' }} · {{ draw.orientation === 'REVERSED' ? '逆位' : '正位' }}</h2>
        </div>
        <button type="button" class="sheet-close" aria-label="关闭牌义" @click="close">关闭</button>
      </header>
      <p class="sheet-meaning">{{ draw.meaning ?? '这张牌暂缺基础牌义。' }}</p>
      <button v-if="image" class="secondary" type="button" :aria-expanded="enlarged" @click="enlarged = !enlarged">{{ enlarged ? '收起大图' : '放大牌图' }}</button>
      <img v-if="image && enlarged" class="sheet-image" :class="{ reversed: draw.orientation === 'REVERSED' }" :src="image" :alt="draw.card?.nameZh + (draw.orientation === 'REVERSED' ? '，逆位' : '，正位')" />
    </div>
  </dialog>
</template>

<style scoped>
.card-meaning-sheet { position:fixed; inset:auto 0 0; width:min(100%,42rem); max-height:85dvh; box-sizing:border-box; margin:0 auto; padding:1.25rem 1.25rem max(1.25rem,env(safe-area-inset-bottom)); border:1px solid #8990ac; border-bottom:0; border-radius:1.25rem 1.25rem 0 0; background:#151e35; color:#fff4de; overflow:auto; }
.card-meaning-sheet::backdrop { background:#080c1bb8; }
header { display:flex; align-items:start; justify-content:space-between; gap:1rem; }
.sheet-position { margin:0 0 .3rem; color:#d8d9ee; font-size:.875rem; }
h2 { margin:0; color:#f4d79b; font-size:1.125rem; line-height:1.6; }
.sheet-close { min-width:48px; min-height:48px; border:0; background:transparent; color:#f4d79b; flex:none; }
.sheet-meaning { line-height:1.85; white-space:pre-wrap; overflow-wrap:anywhere; margin:1rem 0; }
.sheet-image { display:block; width:min(100%,232px); height:auto; margin:1rem auto 0; border-radius:.5rem; }
.reversed { transform:rotate(180deg); }
</style>
