import { request } from './http'

export type UserProfile = {
  id: number
  username: string
  nickname: string
}

export type AuthResponse = {
  token: string
  expiresIn: number
  user: UserProfile
}

export type Spread = {
  code: string
  nameZh: string
  description: string | null
  cardCount: number
}

export type ReadingSummary = {
  sessionId: number
  spreadCode: string
  spreadNameZh: string
  question: string | null
  drawCount: number
  createdAt: string | null
  interpretationStatus: InterpretationStatus
}

export type InterpretationStatus = 'NONE' | 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED'

export const interpretationLabels: Record<InterpretationStatus, string> = {
  NONE: '待生成',
  PENDING: '等待解读',
  RUNNING: '正在解读',
  SUCCESS: '解读完成',
  FAILED: '解读失败',
}

export type InterpretationContent = {
  schemaVersion: number
  overallTheme: string
  summary: string
  cardInterpretations: {
    positionOrder: number
    positionName: string
    cardCode: string
    cardName: string
    orientation: Draw['orientation']
    interpretation: string
  }[]
  connections: string[]
  advice: string[]
  reflectionQuestions: string[]
  safetyNote: string
}

export type Interpretation = {
  status: InterpretationStatus
  content: InterpretationContent | null
  errorCode: string | null
  errorMessage: string | null
  retryable: boolean
  attemptCount: number
  maxAttempts: number
  pollAfterMs: number | null
}

export type Draw = {
  positionOrder: number
  positionName: string | null
  card: { code: string; nameZh: string } | null
  orientation: 'UPRIGHT' | 'REVERSED'
  meaning: string | null
}

export type Reading = Omit<ReadingSummary, 'drawCount' | 'interpretationStatus'> & { draws: Draw[] }
export type ManualDraft = { draftId: string; deckSize: number; positions: string[] }

export type Page<T> = { total: number; page: number; size: number; records: T[] }

export const signIn = (username: string, password: string) =>
  request<AuthResponse>({ url: '/auth/login', method: 'POST', data: { username, password } })

export const signUp = (username: string, password: string) =>
  request<AuthResponse>({ url: '/auth/register', method: 'POST', data: { username, password } })

export const loadSpreads = (signal: AbortSignal) =>
  request<Spread[]>({ url: '/spreads', signal })

export const startManualDraw = (
  token: string,
  data: { spreadCode: string; question: string | null; allowReversed: boolean },
  signal: AbortSignal,
) => request<ManualDraft>({ url: '/readings/manual', method: 'POST', data, signal }, token)

export const finishManualDraw = (token: string, draftId: string, slots: number[], signal: AbortSignal) =>
  request<Reading>({
    url: '/readings/manual/' + encodeURIComponent(draftId) + '/finish',
    method: 'POST',
    data: { slots },
    signal,
  }, token)

export const loadHistory = (token: string, page: number, signal: AbortSignal) =>
  request<Page<ReadingSummary>>({ url: '/readings', params: { page, size: 10 }, signal }, token)

export const loadReading = (token: string, id: string, signal: AbortSignal) =>
  request<Reading>({ url: '/readings/' + encodeURIComponent(id), signal }, token)

export function requestInterpretation(
  token: string, sessionId: string, action: 'load' | 'create' | 'retry', signal: AbortSignal,
) {
  const url = '/readings/' + encodeURIComponent(sessionId) + '/interpretation'
  return request<Interpretation>({
    url: action === 'retry' ? url + '/retry' : url,
    method: action === 'load' ? 'GET' : 'POST',
    signal,
  }, token)
}

export function formatReadingTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '时间未记录'
}
