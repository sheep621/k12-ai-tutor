/**
 * Vite 构建配置
 * - 端口 5173
 * - /api 与 /static/material 代理到后端 SpringBoot(8080)
 */
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'path'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, 'src')
    }
  },
  server: {
    host: '0.0.0.0',
    port: 5173,
    open: true,
    proxy: {
      // 后端 REST 接口代理
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      // 静态素材(上传的资源文件)代理
      '/static/material': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
    chunkSizeWarningLimit: 2000
  }
})
