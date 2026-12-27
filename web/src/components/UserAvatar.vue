<template>
  <span v-if="src" class="ua" :style="{ width: size + 'px', height: size + 'px' }">
    <img :src="src" alt="" class="ua-img" />
  </span>
  <span v-else class="avatar-fallback" :style="{ width: size + 'px', height: size + 'px', fontSize: Math.round(size * 0.44) + 'px', background: color }">
    {{ ch }}
  </span>
</template>

<script setup>
import { computed } from 'vue'
import { imgUrl, avatarColor, initial } from '@/utils/format'

const props = defineProps({
  user: { type: Object, default: () => ({}) },
  size: { type: Number, default: 34 }
})
const src = computed(() => imgUrl(props.user?.avatar || ''))
const ch = computed(() => initial(props.user?.nickname || props.user?.username || '?'))
const color = computed(() => avatarColor(props.user?.nickname || props.user?.username || '?'))
</script>

<style scoped>
.ua { display: inline-block; border-radius: 50%; overflow: hidden; flex-shrink: 0; }
.ua-img { width: 100%; height: 100%; object-fit: cover; display: block; }
</style>
