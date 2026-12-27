<template>
  <div ref="el" :style="{ height, width: '100%' }"></div>
</template>

<script setup>
import * as echarts from 'echarts'
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

/** ECharts 封装：自适应容器尺寸、option 变化自动重绘、卸载时销毁实例 */
const props = defineProps({
  option: { type: Object, default: () => ({}) },
  height: { type: String, default: '300px' }
})
const el = ref(null)
let chart = null
let ro = null

function render() {
  if (!el.value) return
  if (!chart) chart = echarts.init(el.value)
  chart.setOption(props.option || {}, true)
}
onMounted(async () => {
  await nextTick()
  render()
  ro = new ResizeObserver(() => { if (chart) chart.resize() })
  ro.observe(el.value)
})
watch(() => props.option, () => render(), { deep: true })
onBeforeUnmount(() => {
  if (ro) ro.disconnect()
  if (chart) chart.dispose()
  chart = null
})
</script>
