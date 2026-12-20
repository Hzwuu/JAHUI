import { createRouter, createWebHistory } from 'vue-router'
import { useAppStore } from '@/stores/app'
import HomeView from '@/views/HomeView.vue'
import LoginView from '@/views/LoginView.vue'
import HistoryView from '@/views/HistoryView.vue'
import HistoryDetailView from '@/views/HistoryDetailView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    { path: '/register', name: 'register', component: LoginView },
    { path: '/', name: 'home', component: HomeView },
    { path: '/history', name: 'history', component: HistoryView },
    { path: '/history/:id', name: 'history-detail', component: HistoryDetailView },
    { path: '/:pathMatch(.*)*', redirect: { name: 'home' } },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(to => {
  const signedIn = useAppStore().hasSession()
  const accountPage = to.name === 'login' || to.name === 'register'
  if (!signedIn && !accountPage) return { name: 'login', query: { redirect: to.fullPath } }
  if (signedIn && accountPage) return { name: 'home' }
})

export default router
