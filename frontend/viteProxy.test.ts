// @vitest-environment node
import { describe, expect, it } from 'vitest'
import viteConfig from './vite.config'

describe('Vite development API routing', () => {
  it('proxies the health API to the local Spring Boot server', () => {
    expect(viteConfig.server?.proxy?.['/api']).toMatchObject({
      target: 'http://localhost:8080',
      changeOrigin: true,
    })
  })
})
