import axios, { type AxiosRequestConfig } from 'axios'

type Envelope<T> = { code: number; message?: string; data: T }

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

const http = axios.create({ baseURL: '/api', timeout: 20_000 })
export const sessionExpiredEvent = 'jahui-session-expired'
export const aiBudgetExhaustedMessage = '本轮 AI 解读额度已用完'

function fail(status: number, message?: string) {
  if (status === 401 && !message) return new ApiError(status, '登录状态已失效，请重新登录。')
  const safeServiceMessages = new Set([
    'AI 解读服务未配置',
    'AI 解读模型未配置',
    '本次真实验收需先确认占卜记录，请提供历史详情地址',
    '本次模型调用额度已用完',
    aiBudgetExhaustedMessage,
    'AI 解读额度暂时无法核验，请稍后再试',
  ])
  return new ApiError(status, status >= 400 && status < 500 && message
    ? message
    : message && safeServiceMessages.has(message) ? message
    : '暂时无法完成请求，请稍后再试。')
}

export async function request<T>(config: AxiosRequestConfig, token?: string): Promise<T> {
  try {
    const { data } = await http.request<Envelope<T>>({
      ...config,
      headers: token ? { ...config.headers, Authorization: 'Bearer ' + token } : config.headers,
    })
    if (typeof data?.code !== 'number') throw fail(502)
    if (data.code !== 0) throw fail(data.code, data.message)
    return data.data
  } catch (reason) {
    let error = reason
    if (axios.isAxiosError<Envelope<unknown>>(reason)) {
      const response = reason.response
      error = fail(response?.status ?? 503, response?.data?.message)
    }
    if (token && error instanceof ApiError && error.status === 401) {
      window.dispatchEvent(new CustomEvent(sessionExpiredEvent, { detail: token }))
    }
    throw error
  }
}

export function errorMessage(error: unknown) {
  return error instanceof ApiError ? error.message : '暂时无法完成请求，请稍后再试。'
}
