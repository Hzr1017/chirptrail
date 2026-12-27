import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'

/**
 * Axios 实例：
 * - 请求拦截：自动附带 localStorage 中的 JWT
 * - 响应拦截：统一解包 Result（code=200 时返回 data 字段所在完整对象），
 *   401 清除登录态并跳转登录页；其它错误抛出并弹出提示
 */
const request = axios.create({ baseURL: '', timeout: 120000 })

export function getToken() { return localStorage.getItem('ct_token') || '' }

request.interceptors.request.use((config) => {
  const t = getToken()
  if (t) config.headers.Authorization = 'Bearer ' + t
  return config
})

request.interceptors.response.use(
  (response) => {
    if (response.config.responseType === 'blob') return response
    const res = response.data
    if (res && typeof res === 'object' && 'code' in res) {
      if (res.code === 200) return res
      if (res.code === 401) {
        localStorage.removeItem('ct_token')
        localStorage.removeItem('ct_user')
        if (router.currentRoute.value.path !== '/login') router.push('/login')
      }
      if (!response.config.silent) ElMessage.error(res.msg || '请求失败')
      return Promise.reject(res)
    }
    return res
  },
  (error) => {
    const status = error.response?.status
    const data = error.response?.data
    const msg = data?.msg || (status === 401 ? '登录已过期，请重新登录' : status === 403 ? '无权限执行该操作' : status === 413 ? '上传文件过大' : '网络异常，请确认服务是否已启动')
    if (status === 401) {
      localStorage.removeItem('ct_token')
      localStorage.removeItem('ct_user')
      if (router.currentRoute.value.path !== '/login') router.push('/login')
    }
    if (!error.config?.silent) ElMessage.error(msg)
    return Promise.reject(data || { code: status || 500, msg })
  }
)

export default request
