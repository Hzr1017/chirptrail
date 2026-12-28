<script>
import { startPush } from './common/push'

export default {
  onLaunch() {
    console.log('[虫鸣鸟迹] uni-app 启动')
  },
  onShow() {
    startPush()
  }
}
</script>

<style>
@import './common/styles.css';
</style>
