import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { BASE_URL } from '@/config'
import { clearSession, getRefreshToken, getToken, setSession } from '@/utils/auth'

const service = axios.create({
  baseURL: BASE_URL,
  timeout: 60000,
})

const refreshClient = axios.create({
  baseURL: BASE_URL,
  timeout: 10000,
})

const refreshPromises = {}

async function refreshSession(scope) {
  if (refreshPromises[scope]) {
    return refreshPromises[scope]
  }
  const refreshToken = getRefreshToken(scope)
  if (!refreshToken) {
    throw new Error('登录状态已失效')
  }
  refreshPromises[scope] = refreshClient
    .post('/api/public/auth/refresh', { refreshToken })
    .then((response) => {
      const payload = response.data
      if (payload.code !== 1 || !payload.data?.accessToken) {
        throw new Error(payload.msg || '登录状态已失效')
      }
      setSession(scope, payload.data)
      return payload.data
    })
    .finally(() => {
      delete refreshPromises[scope]
    })
  return refreshPromises[scope]
}

service.interceptors.request.use((config) => {
  const scope = config.authScope
  if (scope) {
    const token = getToken(scope)
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
  }
  return config
})

service.interceptors.response.use(
  (response) => {
    if (response.config?.responseType === 'blob') {
      return response.data
    }
    const payload = response.data
    if (payload.code === 1) {
      return payload.data
    }
    const message = payload.msg || '操作失败'
    if (!response.config?.silent) {
      ElMessage.error(message)
    }
    const businessError = new Error(message)
    businessError.userNotified = true
    return Promise.reject(businessError)
  },
  async (error) => {
    const status = error.response?.status
    const config = error.config || {}
    const scope = config.authScope
    if (status === 401 && scope && !config._retry) {
      try {
        const session = await refreshSession(scope)
        config._retry = true
        config.headers = {
          ...(config.headers || {}),
          Authorization: `Bearer ${session.accessToken || session.token}`,
        }
        return service(config)
      } catch (refreshError) {
        clearSession(scope)
        router.push(scope === 'admin' ? '/admin/login' : '/portal/login')
      }
    } else if (status === 401 && scope) {
      clearSession(scope)
      router.push(scope === 'admin' ? '/admin/login' : '/portal/login')
    }
    if (status === 401 && scope) {
      // 登录失效由跳转登录页处理，避免并发请求重复弹出提示。
      error.userNotified = true
      return Promise.reject(error)
    }
    const message = error.response?.data?.msg || '请求失败，请稍后重试'
    if (status === 403 && scope === 'admin' && message.includes('首次登录请先修改密码')) {
      if (router.currentRoute.value.path !== '/admin/account-setup') {
        router.replace('/admin/account-setup')
      }
      error.userNotified = true
      error.userMessage = message
      return Promise.reject(error)
    }
    if (!config.silent) {
      ElMessage.error(message)
    }
    error.userNotified = true
    error.userMessage = message
    return Promise.reject(error)
  }
)

export default service
