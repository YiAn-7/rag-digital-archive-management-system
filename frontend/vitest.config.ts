import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  test: {
    environment: 'jsdom',
    coverage: {
      provider: 'v8',
      reporter: ['text', 'html'],
      include: ['src/api/loans.ts', 'src/views/loan/MyLoansView.vue', 'src/views/loan/ApprovalInboxView.vue', 'src/views/loan/GrantForm.vue', 'src/api/rag.ts', 'src/views/rag/AskView.vue', 'src/components/rag/CitationCard.vue', 'src/api/admin.ts', 'src/views/admin/UserManagementView.vue', 'src/views/admin/RoleManagementView.vue', 'src/views/admin/AuditView.vue', 'src/views/admin/ArchiveOperationsView.vue', 'src/views/admin/StatisticsView.vue'],
      thresholds: {
        lines: 80, branches: 80, functions: 80, statements: 80,
      },
    },
  },
})
