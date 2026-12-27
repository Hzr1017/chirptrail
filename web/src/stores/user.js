import { defineStore } from 'pinia'
import { authApi, publicApi } from '@/api'

/** 登录用户状态：token 与用户信息持久化到 localStorage，刷新页面后自动恢复 */
export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('ct_token') || '',
    user: JSON.parse(localStorage.getItem('ct_user') || 'null'),
    config: null
  }),
  getters: {
    isLogin: (s) => !!s.token,
    role: (s) => s.user?.role || '',
    isAdmin: (s) => s.user?.role === 'ADMIN',
    isExpert: (s) => s.user?.role === 'EXPERT' || s.user?.role === 'ADMIN',
    name: (s) => s.user?.nickname || s.user?.username || '访客'
  },
  actions: {
    setAuth(data) {
      this.token = data.token
      this.user = data.user
      localStorage.setItem('ct_token', data.token)
      localStorage.setItem('ct_user', JSON.stringify(data.user))
    },
    async login(form) {
      const r = await authApi.login(form)
      this.setAuth(r.data)
      return r
    },
    async demoLogin(role) {
      const r = await authApi.demoLogin(role)
      this.setAuth(r.data)
      return r
    },
    async refreshMe() {
      const r = await authApi.me()
      this.user = r.data
      localStorage.setItem('ct_user', JSON.stringify(r.data))
      return r.data
    },
    async loadConfig() {
      if (this.config) return this.config
      const r = await publicApi.config()
      this.config = r.data
      return this.config
    },
    logout() {
      authApi.logout().catch(() => {})
      this.token = ''
      this.user = null
      localStorage.removeItem('ct_token')
      localStorage.removeItem('ct_user')
    }
  }
})
