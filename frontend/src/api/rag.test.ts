import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  post: vi.fn(),
  callback: undefined as undefined | ((request: { headers: Record<string, string> }) => { headers: Record<string, string> }),
}))
vi.mock('axios', () => ({ default: { create: () => ({
  post: mocks.post,
  interceptors: { request: { use: (callback: typeof mocks.callback) => { mocks.callback = callback } } },
}) } }))

import { ragApi } from './rag'

describe('ragApi', () => {
  beforeEach(() => { vi.clearAllMocks() })

  it('adds an authenticated request and unwraps the API data envelope', async () => {
    const result = { answer: '有依据的回答', refused: false, citations: [], traceId: 'trace-1' }
    mocks.post.mockResolvedValue({ data: { code: 'OK', message: 'ok', data: result, traceId: 'trace-1' } })
    sessionStorage.setItem('archive.accessToken', 'rag-token')

    expect(mocks.callback?.({ headers: {} }).headers.Authorization).toBe('Bearer rag-token')
    await expect(ragApi.ask({ question: '查询期限' })).resolves.toEqual(result)
    expect(mocks.post).toHaveBeenCalledWith('/rag/ask', { question: '查询期限' })
    sessionStorage.removeItem('archive.accessToken')
    expect(mocks.callback?.({ headers: {} }).headers.Authorization).toBeUndefined()
  })
})
