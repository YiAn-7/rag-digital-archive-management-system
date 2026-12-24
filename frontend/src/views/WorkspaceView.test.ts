import { mount } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
const mocks = vi.hoisted(() => ({ logout: vi.fn(), replace: vi.fn() }))
vi.mock('../stores/auth', () => ({ auth: { user: { value: { name: 'demo.system', roles: ['SYSTEM_ADMIN'] } }, logout: mocks.logout } }))
vi.mock('vue-router', () => ({ useRouter: () => ({ currentRoute: { value: { path: '/forbidden' } }, replace: mocks.replace }) }))
import WorkspaceView from './WorkspaceView.vue'
beforeEach(() => vi.resetAllMocks())
it('shows role identity and forbidden status, then signs out', async () => {
  const view = mount(WorkspaceView)
  expect(view.text()).toContain('SYSTEM_ADMIN')
  expect(view.text()).toContain('当前账号没有访问此页面的权限。')
  await view.get('button').trigger('click')
  expect(mocks.logout).toHaveBeenCalledOnce()
  expect(mocks.replace).toHaveBeenCalledWith('/login')
})
