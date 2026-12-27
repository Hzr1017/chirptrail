import { createRouter, createWebHashHistory } from 'vue-router'
import { getToken } from './api'

// 移动端使用 hash 路由，部署在 /m/ 子路径下无需服务端重写
const routes = [
  { path: '/login', component: () => import('./views/Login.vue'), meta: { public: true, title: '登录' } },
  { path: '/', redirect: '/home' },
  { path: '/home', component: () => import('./views/Home.vue'), meta: { title: '首页', tab: 0 } },
  { path: '/identify', component: () => import('./views/Identify.vue'), meta: { title: '识物上报', tab: 1 } },
  { path: '/chat', component: () => import('./views/Chat.vue'), meta: { title: 'AI 问答', tab: 2 } },
  { path: '/activities', component: () => import('./views/Activities.vue'), meta: { title: '活动', tab: 3 } },
  { path: '/mine', component: () => import('./views/Mine.vue'), meta: { title: '我的', tab: 4 } },
  { path: '/species', component: () => import('./views/Species.vue'), meta: { title: '物种图鉴' } },
  { path: '/species/:id', component: () => import('./views/SpeciesDetail.vue'), meta: { title: '物种详情' } },
  { path: '/my-obs', component: () => import('./views/MyObs.vue'), meta: { title: '我的观测' } },
  { path: '/activity/:id', component: () => import('./views/ActivityDetail.vue'), meta: { title: '活动详情' } },
  { path: '/notices', component: () => import('./views/Notices.vue'), meta: { title: '公告' } },
  { path: '/:pathMatch(.*)*', redirect: '/home' }
]

const router = createRouter({ history: createWebHashHistory(), routes, scrollBehavior: () => ({ top: 0 }) })

router.beforeEach((to) => {
  document.title = (to.meta.title ? to.meta.title + ' · ' : '') + '虫鸣鸟迹'
  if (to.meta.public) return true
  if (!getToken()) return { path: '/login', query: { redirect: to.fullPath } }
  return true
})

export default router
