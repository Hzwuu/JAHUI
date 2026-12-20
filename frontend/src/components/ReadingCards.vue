<script setup lang="ts">
import type { Reading } from '@/api/tarot'

const props = defineProps<{ reading: Reading; revealed?: number[]; inspectOnly?: boolean }>()
const emit = defineEmits<{ reveal: [positionOrder: number]; inspect: [positionOrder: number] }>()

const isRevealed = (order: number) => props.revealed === undefined || props.revealed.includes(order)
const cardImage = (code: string) => import.meta.env.BASE_URL + 'cards/' + encodeURIComponent(code) + '.jpg'
</script>

<template>
  <ol class="spread-grid">
    <li v-for="draw in reading.draws" :key="draw.positionOrder" class="spread-card">
      <p class="position">{{ draw.positionName ?? '第 ' + draw.positionOrder + ' 张' }}</p>
      <button
        v-if="!isRevealed(draw.positionOrder)"
        class="card-back"
        type="button"
        :aria-label="'翻开第 ' + draw.positionOrder + ' 张牌'"
        @click="emit('reveal', draw.positionOrder)"
      >
        <span class="card-moon" aria-hidden="true">☾</span>
        <span>翻开</span>
      </button>
      <template v-else>
        <button v-if="inspectOnly" class="inspect-card" type="button" :aria-label="'查看' + draw.positionName + '牌义：' + draw.card?.nameZh" @click="emit('inspect', draw.positionOrder)">
          <img v-if="draw.card" class="card-face" :class="{ reversed: draw.orientation === 'REVERSED' }" :src="cardImage(draw.card.code)" :alt="draw.card.nameZh" width="400" height="660" />
        </button>
        <template v-else>
        <img
          v-if="draw.card"
          class="card-face"
          :class="{ reversed: draw.orientation === 'REVERSED' }"
          :src="cardImage(draw.card.code)"
          :alt="draw.card.nameZh + (draw.orientation === 'REVERSED' ? '，逆位' : '，正位')"
          width="400"
          height="660"
        />
        <h2>{{ draw.card?.nameZh ?? '卡牌已不可用' }}</h2>
        <p class="orientation">{{ draw.orientation === 'REVERSED' ? '逆位' : '正位' }}</p>
        <p class="card-meaning">{{ draw.meaning ?? '这张牌暂缺基础牌义。' }}</p>
        </template>
      </template>
    </li>
  </ol>
</template>

<style scoped>
.inspect-card { padding:0; border:0; background:transparent; color:inherit; }
</style>
