import { expect, it, vi } from 'vitest'
const hooks = vi.hoisted(() => ({ request: vi.fn(), failure: vi.fn() }))
const http = vi.hoisted(() => ({ post: vi.fn(), get: vi.fn(), interceptors: {
  request: { use: vi.fn((success) => { hooks.request = success as typeof hooks.request }) },
  response: { use: vi.fn((_success, fail) => { hooks.failure = fail as typeof hooks.failure }) },
} }))
vi.mock('axios', () => ({ default: { create: () => http, isAxiosError: (error: unknown) => (error as { isAxiosError?: boolean }).isAxiosError === true } }))
import { authApi, onUnauthorized } from './auth'
it('sends credentials, reads response envelopes, and attaches a stored token', async () => {
  const user = { id: 1, name: 'demo', departmentId: 100, roles: ['EMPLOYEE'] }
  http.post.mockResolvedValue({ data: { data: { accessToken: 'token', expiresAt: 'date', user } } })
  http.get.mockResolvedValue({ data: { data: user } })
  expect(await authApi.login('demo', 'password')).toEqual({ accessToken: 'token', expiresAt: 'date', user })
  expect(await authApi.me()).toEqual(user)
  sessionStorage.setItem('archive.accessToken', 'token')
  expect(hooks.request({ headers: {} })).toEqual({ headers: { Authorization: 'Bearer token' } })
  expect(hooks.request({ url: '/auth/login', headers: {} })).toEqual({ url: '/auth/login', headers: {} })
})
it('omits missing token and clears stored token on 401', async () => {
  sessionStorage.removeItem('archive.accessToken')
  expect(hooks.request({ headers: {} })).toEqual({ headers: {} })
  sessionStorage.setItem('archive.accessToken', 'stale')
  await expect(hooks.failure({ isAxiosError: true, response: { status: 401 } })).rejects.toBeDefined()
  expect(sessionStorage.getItem('archive.accessToken')).toBeNull()
  sessionStorage.setItem('archive.accessToken', 'other')
  await expect(hooks.failure(new Error('network'))).rejects.toThrow('network')
  expect(sessionStorage.getItem('archive.accessToken')).toBe('other')
  const clear = vi.fn()
  onUnauthorized(clear)
  await expect(hooks.failure({ isAxiosError: true, response: { status: 401 } })).rejects.toBeDefined()
  expect(clear).toHaveBeenCalledOnce()
})
