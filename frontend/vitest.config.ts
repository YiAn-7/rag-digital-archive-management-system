import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  test: {
    environment: 'jsdom',
    coverage: {
      provider: 'v8',
      reporter: ['text', 'html'],
      thresholds: {
        lines: 80, branches: 80, functions: 80, statements: 80,
        'src/api/auth.ts': { lines: 80, branches: 80, functions: 80 },
        'src/stores/auth.ts': { lines: 80, branches: 80, functions: 80 },
        'src/router/index.ts': { lines: 80, branches: 80, functions: 80 },
        'src/views/LoginView.vue': { lines: 80, branches: 80, functions: 80 },
      },
    },
  },
})
