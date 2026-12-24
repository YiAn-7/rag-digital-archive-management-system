import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import App from './App.vue'

vi.mock('vue-router', () => ({ RouterView: { template: '<main>路由页面</main>' } }))

describe('app shell', () => {
  it('renders the active route', () => {
    expect(mount(App).text()).toContain('路由页面')
  })
})
