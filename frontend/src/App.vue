<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAppStore } from './stores/app'

const app = useAppStore()
const router = useRouter()

function logout() {
  app.endSession()
  void router.replace({ name: 'login' })
}
</script>

<template>
  <header v-if="app.session" class="site-header">
    <div class="header-inner">
      <RouterLink class="wordmark" :to="{ name: 'home' }">
        <span aria-hidden="true">☾</span> JAHUI
      </RouterLink>
      <nav class="site-nav" aria-label="主导航">
        <RouterLink :to="{ name: 'home' }">抽牌</RouterLink>
        <RouterLink :to="{ name: 'history' }">历史</RouterLink>
        <button type="button" class="logout" @click="logout">退出</button>
      </nav>
    </div>
  </header>
  <RouterView />
</template>
