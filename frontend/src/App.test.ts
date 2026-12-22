import { mount, flushPromises } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'
import App from './App.vue'

vi.mock('axios', () => ({ default: { get: vi.fn() } }))

describe('home page', () => {
  afterEach(() => vi.resetAllMocks())

  it('shows the system name and API health status', async () => {
    vi.mocked(axios.get).mockResolvedValue({ data: { status: 'UP' } })
    const wrapper = mount(App)
    await flushPromises()

    expect(wrapper.get('h1').text()).toBe('数字档案 RAG 系统')
    expect(wrapper.text()).toContain('API 健康状态：UP')
  })

  it('shows an unavailable state when the API request fails', async () => {
    vi.mocked(axios.get).mockRejectedValue(new Error('connection refused'))
    const wrapper = mount(App)
    await flushPromises()

    expect(wrapper.text()).toContain('API 健康状态：不可用')
  })
})
