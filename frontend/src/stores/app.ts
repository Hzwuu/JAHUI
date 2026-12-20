import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { AuthResponse, UserProfile } from '@/api/tarot'

type Session = { token: string; user: UserProfile; expiresAt: number }
const sessionKey = 'jahui.session'

function isValid(cached: Session | null): cached is Session {
  return !!cached && typeof cached.token === 'string' && cached.token.length > 0 &&
    typeof cached.expiresAt === 'number' && cached.expiresAt > Date.now() &&
    typeof cached.user?.username === 'string'
}

function readSession(): Session | null {
  try {
    const cached = JSON.parse(localStorage.getItem(sessionKey) ?? 'null') as Session | null
    if (isValid(cached)) return cached
    localStorage.removeItem(sessionKey)
    // 迁移旧版保存在 sessionStorage 的会话。
    const legacy = JSON.parse(sessionStorage.getItem(sessionKey) ?? 'null') as Session | null
    sessionStorage.removeItem(sessionKey)
    if (isValid(legacy)) {
      localStorage.setItem(sessionKey, JSON.stringify(legacy))
      return legacy
    }
  } catch {
    // Storage may be unavailable in restricted browsing modes.
  }
  return null
}

export const useAppStore = defineStore('app', () => {
  const session = ref<Session | null>(readSession())

  function startSession(auth: AuthResponse) {
    session.value = { token: auth.token, user: auth.user, expiresAt: Date.now() + auth.expiresIn * 1000 }
    try {
      localStorage.setItem(sessionKey, JSON.stringify(session.value))
    } catch {
      // The current page can still use the in-memory session.
    }
  }

  function endSession() {
    session.value = null
    try {
      localStorage.removeItem(sessionKey)
      sessionStorage.removeItem(sessionKey)
    } catch {
      // The in-memory session has already been cleared.
    }
  }

  function hasSession() {
    if (!session.value) return false
    if (session.value.expiresAt > Date.now()) return true
    endSession()
    return false
  }

  return { session, startSession, endSession, hasSession }
})
