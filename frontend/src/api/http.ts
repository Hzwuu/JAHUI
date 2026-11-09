import axios from 'axios'

/**
 * 统一 Axios 实例:
 * - 前端一律以 /api 前缀请求
 * - 开发环境由 Vite 代理转发到后端(见 vite.config.ts)
 * - 生产环境由 Nginx 反向代理(后续阶段配置)
 */
const http = axios.create({
  baseURL: '/api',
  timeout: 30_000,
})

http.interceptors.response.use(
  (response) => response,
  (error) => {
    console.error('[api]', error?.message ?? error)
    return Promise.reject(error)
  },
)

export default http
