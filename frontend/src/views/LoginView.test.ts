import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import LoginView from './LoginView.vue'
const mocks = vi.hoisted(() => ({ login: vi.fn(), replace: vi.fn() }))
vi.mock('../stores/auth', () => ({ auth: { login: mocks.login } }))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace: mocks.replace }) }))
beforeEach(() => vi.resetAllMocks())
it('submits credentials and opens the home page', async () => {
  mocks.login.mockResolvedValue(undefined)
  const view = mount(LoginView)
  await view.get('input[name="username"]').setValue('demo.employee')
  await view.get('input[name="password"]').setValue('secret')
  await view.get('form').trigger('submit')
  await flushPromises()
  expect(mocks.login).toHaveBeenCalledWith('demo.employee', 'secret')
  expect(mocks.replace).toHaveBeenCalledWith('/')
})
it('shows a safe failure message and allows retry', async () => {
  mocks.login.mockRejectedValue(new Error('private backend detail'))
  const view = mount(LoginView)
  await view.get('form').trigger('submit')
  await flushPromises()
  expect(view.get('[role="alert"]').text()).toBe('登录失败，请检查账号和密码后重试。')
  expect(view.get('button').attributes('disabled')).toBeUndefined()
})
