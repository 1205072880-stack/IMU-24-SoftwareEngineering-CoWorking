import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { staffProxy } from '../shared/staffProxy.js'
import path from 'path'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [vue()],
  resolve: {
    dedupe: ['vue', 'echarts'],
    alias: {
      '@': path.resolve(__dirname, 'src')
    }
  },
  optimizeDeps: {
    include: ['echarts/core', 'echarts/charts', 'echarts/components', 'echarts/renderers']
  },
  server: {
    fs: { allow: ['.', '../shared/assets'] },
    host: '127.0.0.1',
    port: 3001,
    strictPort: true,
    proxy: {
      '/ws': { target: 'ws://127.0.0.1:8080', ws: true, configure: staffProxy('merchant') },
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
        configure: staffProxy('merchant'),
        rewrite: (path) => path.replace(/^\/api/, '')
      }
    }
  }
})

