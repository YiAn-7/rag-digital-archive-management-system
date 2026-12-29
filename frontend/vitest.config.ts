import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  test: {
    environment: 'jsdom',
    coverage: {
      provider: 'v8',
      reporter: ['text', 'html'],
      include: ['src/api/loans.ts', 'src/views/loan/MyLoansView.vue', 'src/views/loan/ApprovalInboxView.vue', 'src/views/loan/GrantForm.vue', 'src/api/rag.ts', 'src/views/rag/AskView.vue', 'src/components/rag/CitationCard.vue'],
      thresholds: {
        lines: 80, branches: 80, functions: 80, statements: 80,
      },
    },
  },
})
