// 页面导航助手（uni-app 页面路径）
export const PAGES = {
  login: '/pages/login/login',
  home: '/pages/home/home',
  identify: '/pages/identify/identify',
  chat: '/pages/chat/chat',
  activities: '/pages/activities/activities',
  mine: '/pages/mine/mine',
  species: '/pages/species/species',
  speciesDetail: '/pages/species-detail/species-detail',
  myObs: '/pages/my-obs/my-obs',
  activityDetail: '/pages/activity-detail/activity-detail',
  notices: '/pages/notices/notices'
}

export function go(url) {
  uni.navigateTo({ url })
}

export function goTab(url) {
  uni.reLaunch({ url })
}

export function back(fallback) {
  const stack = getCurrentPages()
  if (stack && stack.length > 1) uni.navigateBack()
  else uni.reLaunch({ url: fallback || PAGES.home })
}

export function toast(title) {
  uni.showToast({ title: String(title || ''), icon: 'none', duration: 1800 })
}

export function okToast(title) {
  uni.showToast({ title: String(title || ''), icon: 'none', duration: 1800 })
}

export function confirm(title, content) {
  return new Promise((resolve) => {
    uni.showModal({
      title: title || '提示',
      content: content || '',
      confirmColor: '#1f7a5a',
      success: (res) => resolve(!!res.confirm),
      fail: () => resolve(false)
    })
  })
}
