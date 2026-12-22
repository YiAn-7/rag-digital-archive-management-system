import { expect, it, vi } from 'vitest'

const app = vi.hoisted(() => ({ use: vi.fn(), mount: vi.fn() }))

vi.mock('vue', () => ({ createApp: vi.fn(() => app) }))
vi.mock('element-plus', () => ({ default: { name: 'ElementPlus' } }))
vi.mock('./App.vue', () => ({ default: { name: 'App' } }))

import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import App from './App.vue'

it('mounts the system app with Element Plus at the root element', async () => {
  app.use.mockReturnValue(app)
  await import('./main')

  expect(createApp).toHaveBeenCalledWith(App)
  expect(app.use).toHaveBeenCalledWith(ElementPlus)
  expect(app.mount).toHaveBeenCalledWith('#app')
})
