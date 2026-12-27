import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

/**
 * 路由表：meta.title 用于面包屑与页面标题，meta.roles 限定可访问角色（缺省为所有已登录用户）
 */
const routes = [
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue'), meta: { title: '登录', public: true } },
  { path: '/screen', name: 'screen', component: () => import('@/views/Screen.vue'), meta: { title: '数据可视化大屏' } },
  {
    path: '/',
    component: () => import('@/layout/AdminLayout.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'dashboard', component: () => import('@/views/Dashboard.vue'), meta: { title: '工作台', icon: 'Odometer', group: '总览' } },
      { path: 'species', name: 'species', component: () => import('@/views/SpeciesView.vue'), meta: { title: '物种图鉴', icon: 'Collection', group: '观测业务' } },
      { path: 'identify', name: 'identify', component: () => import('@/views/AiRecognize.vue'), meta: { title: 'AI 识别', icon: 'Camera', group: '观测业务' } },
      { path: 'chat', name: 'chat', component: () => import('@/views/AiChat.vue'), meta: { title: 'AI 问答', icon: 'ChatDotRound', group: '观测业务' } },
      { path: 'mine', name: 'mine', component: () => import('@/views/MyObservations.vue'), meta: { title: '我的观测', icon: 'Notebook', group: '观测业务' } },
      { path: 'audit', name: 'audit', component: () => import('@/views/AuditWorkbench.vue'), meta: { title: '审核工作台', icon: 'Finished', group: '审核与数据', roles: ['EXPERT', 'ADMIN'] } },
      { path: 'observations', name: 'observations', component: () => import('@/views/ObservationManage.vue'), meta: { title: '观测数据', icon: 'DataLine', group: '审核与数据', roles: ['EXPERT', 'ADMIN'] } },
      { path: 'activities', name: 'activities', component: () => import('@/views/ActivitiesView.vue'), meta: { title: '活动管理', icon: 'Flag', group: '运营管理', roles: ['EXPERT', 'ADMIN'] } },
      { path: 'feedbacks', name: 'feedbacks', component: () => import('@/views/FeedbackView.vue'), meta: { title: '评价反馈', icon: 'ChatLineSquare', group: '运营管理', roles: ['EXPERT', 'ADMIN'] } },
      { path: 'regions', name: 'regions', component: () => import('@/views/RegionsView.vue'), meta: { title: '观测区域', icon: 'MapLocation', group: '运营管理', roles: ['ADMIN'] } },
      { path: 'notices', name: 'notices', component: () => import('@/views/NoticesView.vue'), meta: { title: '公告管理', icon: 'Bell', group: '运营管理', roles: ['ADMIN'] } },
      { path: 'users', name: 'users', component: () => import('@/views/UsersView.vue'), meta: { title: '用户管理', icon: 'User', group: '系统管理', roles: ['ADMIN'] } },
      { path: 'ai-config', name: 'ai-config', component: () => import('@/views/AiConfigView.vue'), meta: { title: 'AI 与参数', icon: 'MagicStick', group: '系统管理', roles: ['ADMIN'] } },
      { path: 'monitor', name: 'monitor', component: () => import('@/views/MonitorView.vue'), meta: { title: '系统监控', icon: 'Monitor', group: '系统管理', roles: ['ADMIN'] } },
      { path: 'logs', name: 'logs', component: () => import('@/views/LogsView.vue'), meta: { title: '日志审计', icon: 'Tickets', group: '系统管理', roles: ['ADMIN'] } },
      { path: 'profile', name: 'profile', component: () => import('@/views/ProfileView.vue'), meta: { title: '个人中心', icon: 'Setting', hidden: true } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  const store = useUserStore()
  document.title = (to.meta.title ? to.meta.title + ' · ' : '') + '虫鸣鸟迹'
  if (to.meta.public) {
    if (store.isLogin && to.path === '/login') return '/dashboard'
    return true
  }
  if (!store.isLogin) return { path: '/login', query: { redirect: to.fullPath } }
  const roles = to.meta.roles
  if (roles && roles.length && !roles.includes(store.role)) {
    return '/dashboard'
  }
  return true
})

export default router
