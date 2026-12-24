import { expect, it, vi } from 'vitest'
import { ref } from 'vue'
import router, { authorizeRoute, createAuthGuard } from './index'

it('requires login and checks required roles after restoring identity', async () => {
  const store = { user: ref<null | { id: number; name: string; departmentId: number | null; roles: string[] }>(null), restore: vi.fn().mockResolvedValue(undefined) }
  expect(await authorizeRoute({ path: '/admin', meta: { roles: ['SYSTEM_ADMIN'] } }, store)).toEqual('/login')
  expect(store.restore).toHaveBeenCalledOnce()
  store.user.value = { id: 1, name: 'demo', departmentId: null, roles: ['EMPLOYEE'] }
  expect(await authorizeRoute({ path: '/admin', meta: { roles: ['SYSTEM_ADMIN'] } }, store)).toEqual('/forbidden')
  store.user.value = { id: 1, name: 'demo', departmentId: null, roles: ['SYSTEM_ADMIN'] }
  expect(await authorizeRoute({ path: '/admin', meta: { roles: ['SYSTEM_ADMIN'] } }, store)).toBe(true)
  expect(await authorizeRoute({ path: '/', meta: {} }, store)).toBe(true)
  expect(await authorizeRoute({ path: '/login', meta: { public: true } }, store)).toBe(true)
  expect(await createAuthGuard(store)({ path: '/', meta: {} } as never)).toBe(true)
})

it('runs the configured public route guard and resolves lazy route components', async () => {
  await router.push('/login')
  await router.isReady()
  expect(router.currentRoute.value.path).toBe('/login')
  for (const route of router.getRoutes()) {
    const component = route.components?.default
    if (typeof component === 'function') await (component as () => Promise<unknown>)()
  }
})
