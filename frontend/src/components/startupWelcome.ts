export type WelcomeState = { visible: boolean; reduced: boolean }
export const WELCOME_DURATION = 4100
export const WELCOME_WATCHDOG = 4600
export const WELCOME_REDUCED_DURATION = 1200

// A small injectable browser boundary keeps timing and lifecycle tests offline.
export type WelcomeEnvironment = {
  now: () => number
  navigationType: () => string | undefined
  hidden: () => boolean
  reducedMotion: () => boolean
  setTimer: (callback: () => void, delay: number) => number
  clearTimer: (timer: number) => void
  listen: (event: 'visibilitychange' | 'pagehide' | 'pageshow' | 'focus' | 'freeze' | 'motion', callback: (event?: { persisted?: boolean }) => void) => () => void
}

function browserEnvironment(): WelcomeEnvironment {
  const motion = window.matchMedia('(prefers-reduced-motion: reduce)')
  return {
    now: () => Date.now(),
    navigationType: () => {
      const entry = performance.getEntriesByType?.('navigation')[0] as PerformanceNavigationTiming | undefined
      if (entry?.type) return entry.type
      // Older WebViews may only expose the legacy navigation entry.
      const legacy = (performance as Performance & { navigation?: { type?: number } }).navigation?.type
      return legacy === 1 ? 'reload' : legacy === 2 ? 'back_forward' : undefined
    },
    hidden: () => document.visibilityState === 'hidden',
    reducedMotion: () => motion.matches,
    setTimer: (callback, delay) => window.setTimeout(callback, delay),
    clearTimer: timer => window.clearTimeout(timer),
    listen: (event, callback) => {
      const target = event === 'motion' ? motion
        : event === 'visibilitychange' || event === 'freeze' ? document : window
      const name = event === 'motion' ? 'change' : event
      const listener = (value: Event) => callback(value as PageTransitionEvent)
      target.addEventListener(name, listener)
      return () => target.removeEventListener(name, listener)
    },
  }
}

export function createStartupWelcome(update: (state: WelcomeState) => void, supplied?: WelcomeEnvironment) {
  let environment: WelcomeEnvironment | undefined
  let started = false
  let ended = false
  let reduced = false
  let deadline = 0
  const timers: number[] = []
  const listeners: (() => void)[] = []

  function finish() {
    if (ended) return
    ended = true
    for (const timer of timers.splice(0)) { try { environment?.clearTimer(timer) } catch { /* Keep releasing. */ } }
    for (const remove of listeners.splice(0)) { try { remove() } catch { /* Keep releasing. */ } }
    update({ visible: false, reduced })
  }

  function checkResume(event?: { persisted?: boolean }) {
    try {
      if (!environment || event?.persisted || environment.hidden() || environment.now() >= deadline) finish()
    } catch { finish() }
  }

  function start() {
    if (started || ended) return
    started = true
    try {
      environment = supplied ?? browserEnvironment()
      const navigation = environment.navigationType()
      if (navigation === 'reload' || navigation === 'back_forward' || environment.hidden()) {
        finish()
        return
      }
      reduced = environment.reducedMotion()
      deadline = environment.now() + (reduced ? WELCOME_REDUCED_DURATION : WELCOME_DURATION)
      // Install both exits before showing anything; no animation event is required.
      timers.push(environment.setTimer(finish, reduced ? WELCOME_REDUCED_DURATION : WELCOME_DURATION))
      timers.push(environment.setTimer(finish, WELCOME_WATCHDOG))
      for (const event of ['visibilitychange', 'pageshow', 'focus'] as const) listeners.push(environment.listen(event, checkResume))
      for (const event of ['pagehide', 'freeze'] as const) listeners.push(environment.listen(event, finish))
      listeners.push(environment.listen('motion', () => {
        try {
          if (!ended && environment?.reducedMotion()) {
            reduced = true
            deadline = Math.min(deadline, environment.now() + WELCOME_REDUCED_DURATION)
            timers.push(environment.setTimer(finish, Math.max(0, deadline - environment.now())))
            update({ visible: true, reduced })
          }
        } catch { finish() }
      }))
      update({ visible: true, reduced })
    } catch { finish() }
  }

  return { start, finish }
}
