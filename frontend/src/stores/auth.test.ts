import { beforeEach, expect, it, vi } from 'vitest'
import { createAuthStore } from './auth'

const profile = { id: 101, name: 'demo.employee', departmentId: 100, roles: ['EMPLOYEE'] }
const api = { login: vi.fn(), me: vi.fn() }
beforeEach(() => { sessionStorage.clear(); vi.resetAllMocks() })
it('stores a login token and restores identity from the server', async () => {
  api.login.mockResolvedValue({ accessToken: 'token', expiresAt: '2099-01-01T00:00:00Z', user: profile })
  const store = createAuthStore(api)
  await store.login('demo.employee', 'secret')
  expect(store.user.value).toEqual(profile)
  expect(sessionStorage.getItem('archive.accessToken')).toBe('token')
  api.me.mockResolvedValue(profile)
  const restored = createAuthStore(api)
  await restored.restore()
  expect(restored.user.value).toEqual(profile)
  restored.logout()
  expect(restored.token.value).toBeNull()
  expect(restored.user.value).toBeNull()
})
it('clears expired sessions and propagates login errors', async () => {
  sessionStorage.setItem('archive.accessToken', 'old')
  api.me.mockRejectedValue(new Error('401'))
  const store = createAuthStore(api)
  await store.restore()
  expect(store.token.value).toBeNull()
  api.login.mockRejectedValue(new Error('bad credentials'))
  await expect(store.login('x', 'y')).rejects.toThrow('bad credentials')
  await store.restore()
  expect(api.me).toHaveBeenCalledTimes(1)
})
