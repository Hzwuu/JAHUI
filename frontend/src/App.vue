<script setup lang="ts">
import { onBeforeUnmount, onErrorCaptured, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAppStore } from './stores/app'
import StartupWelcome from './components/StartupWelcome.vue'
import BrandMoon from './components/BrandMoon.vue'
import { createStartupWelcome } from './components/startupWelcome'

const app = useAppStore()
const router = useRouter()
const welcomeVisible = ref(false)
const welcomeReduced = ref(false)
const welcome = createStartupWelcome(state => {
  welcomeVisible.value = state.visible
  welcomeReduced.value = state.reduced
})
welcome.start()
function finishWelcome() {
  welcome.finish()
  welcomeVisible.value = false
}
onBeforeUnmount(finishWelcome)
onErrorCaptured((_error, instance) => {
  if (instance?.$options.name === 'StartupWelcome') {
    finishWelcome()
    return false
  }
  // Errors from the actual application keep their existing handling.
})

function logout() {
  app.endSession()
  void router.replace({ name: 'login' })
}
</script>

<template>
  <div :inert="welcomeVisible" :aria-hidden="welcomeVisible ? 'true' : undefined">
  <a class="skip-link" href="#main-content">跳到主要内容</a>
  <header v-if="app.session" class="site-header">
    <div class="header-inner">
      <RouterLink class="wordmark" :to="{ name: 'home' }">
        <BrandMoon /> JAHUI
      </RouterLink>
      <nav class="site-nav" aria-label="主导航">
        <RouterLink :to="{ name: 'home' }">抽牌</RouterLink>
        <RouterLink :to="{ name: 'history' }">历史</RouterLink>
        <button type="button" class="logout" @click="logout">退出</button>
      </nav>
    </div>
  </header>
  <div id="main-content" tabindex="-1"><RouterView /></div>
  </div>
  <StartupWelcome v-if="welcomeVisible" :reduced="welcomeReduced" @finish="finishWelcome" />
</template>
