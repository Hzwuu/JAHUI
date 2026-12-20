import { createPinia } from 'pinia'
import { createApp } from 'vue'

import App from './App.vue'
import { sessionExpiredEvent } from './api/http'
import router from './router'
import { useAppStore } from './stores/app'
import './style.css'
import './typography.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)

const sessionStore = useAppStore()
window.addEventListener(sessionExpiredEvent, event => {
  const requestToken = (event as CustomEvent<unknown>).detail
  if (sessionStore.session?.token !== requestToken) return
  sessionStore.endSession()
  const current = router.currentRoute.value
  void router.replace({ name: 'login', query: { redirect: current.fullPath } })
})

app.mount('#app')

if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    void navigator.serviceWorker.register('/sw.js').catch(() => {})
  })
}
