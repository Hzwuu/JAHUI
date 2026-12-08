import { createPinia } from 'pinia'
import { createApp } from 'vue'

import App from './App.vue'
import { sessionExpiredEvent } from './api/http'
import router from './router'
import { useAppStore } from './stores/app'
import './style.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)

const sessionStore = useAppStore()
window.addEventListener(sessionExpiredEvent, event => {
  const requestToken = (event as CustomEvent<unknown>).detail
  if (sessionStore.session?.token !== requestToken) return
  sessionStore.endSession()
  void router.replace({ name: 'login' })
})

app.mount('#app')
