import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 移动端 H5：构建产物部署到 Tomcat 的 /m/ 路径下（base: '/m/'），开发时通过代理访问后端
export default defineConfig({
  base: '/m/',
  plugins: [vue()],
  server: {
    port: 5174,
    host: '127.0.0.1',
    proxy: {
      '/api': { target: 'http://127.0.0.1:8080', changeOrigin: true },
      '/uploads': { target: 'http://127.0.0.1:8080', changeOrigin: true }
    }
  },
  build: {
    outDir: 'dist',
    chunkSizeWarningLimit: 1600
  }
})
