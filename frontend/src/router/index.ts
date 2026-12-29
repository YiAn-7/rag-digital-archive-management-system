import { createRouter, createWebHistory, type RouteLocationNormalized } from 'vue-router'
import { auth } from '../stores/auth'

export type RouteStore = Pick<typeof auth, 'user' | 'restore'>
export async function authorizeRoute(to: Pick<RouteLocationNormalized, 'path' | 'meta'>, store: RouteStore = auth): Promise<true | string> {
  if (to.meta.public) return true
  if (!store.user.value) await store.restore()
  if (!store.user.value) return '/login'
  const roles = to.meta.roles as string[] | undefined
  if (roles?.length && !roles.some((role) => store.user.value?.roles.includes(role))) return '/forbidden'
  return true
}
const router = createRouter({ history: createWebHistory(), routes: [
  { path: '/login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
  { path: '/', component: () => import('../views/WorkspaceView.vue') },
  { path: '/archives', component: () => import('../views/archive/ArchiveListView.vue') },
  { path: '/archives/new', component: () => import('../views/archive/ArchiveEditorView.vue'), meta: { roles: ['SYSTEM_ADMIN', 'ARCHIVE_ADMIN'] } },
  { path: '/archives/:id', component: () => import('../views/archive/ArchiveDetailView.vue') },
  { path: '/archives/:id/edit', component: () => import('../views/archive/ArchiveEditorView.vue'), meta: { roles: ['SYSTEM_ADMIN', 'ARCHIVE_ADMIN'] } },
  { path: '/loans', component: () => import('../views/loan/MyLoansView.vue') },
  { path: '/rag', component: () => import('../views/rag/AskView.vue') },
  { path: '/approvals/leader', component: () => import('../views/loan/ApprovalInboxView.vue'), meta: { roles: ['DEPARTMENT_LEADER'], stage: 'LEADER' } },
  { path: '/approvals/archive', component: () => import('../views/loan/ApprovalInboxView.vue'), meta: { roles: ['SYSTEM_ADMIN', 'ARCHIVE_ADMIN'], stage: 'ADMIN' } },
  { path: '/admin', component: () => import('../views/admin/StatisticsView.vue'), meta: { roles: ['SYSTEM_ADMIN', 'ARCHIVE_ADMIN'] } },
  { path: '/admin/users', component: () => import('../views/admin/UserManagementView.vue'), meta: { roles: ['SYSTEM_ADMIN'] } },
  { path: '/admin/roles', component: () => import('../views/admin/RoleManagementView.vue'), meta: { roles: ['SYSTEM_ADMIN'] } },
  { path: '/admin/audit', component: () => import('../views/admin/AuditView.vue'), meta: { roles: ['SYSTEM_ADMIN', 'ARCHIVE_ADMIN'] } },
  { path: '/admin/operations', component: () => import('../views/admin/ArchiveOperationsView.vue'), meta: { roles: ['SYSTEM_ADMIN', 'ARCHIVE_ADMIN'] } },
  { path: '/forbidden', component: () => import('../views/WorkspaceView.vue') },
] })
export function createAuthGuard(store: RouteStore = auth) {
  return async (to: RouteLocationNormalized) => authorizeRoute(to, store)
}
router.beforeEach(createAuthGuard())
export default router
