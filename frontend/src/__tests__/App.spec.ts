import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'

// DEMO_MODE is fixed at build time, so each test loads the app with its own value
async function mountApp(demoMode: boolean) {
  vi.resetModules()
  vi.doMock('@/config', () => ({ DEMO_MODE: demoMode, DEMO_PASSWORD: undefined }))
  const { default: App } = await import('../App.vue')
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: {} }],
  })
  await router.push('/')
  const wrapper = mount(App, { global: { plugins: [router] } })
  await flushPromises()
  return wrapper
}

const docsLink = (wrapper: Awaited<ReturnType<typeof mountApp>>) =>
  wrapper.find('a[href="/docs/index.html"]')

describe('App header', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    // The app pings the server on start; answer so it settles
    vi.stubGlobal(
      'fetch',
      vi.fn(() => Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({}) })),
    )
  })
  afterEach(() => {
    vi.doUnmock('@/config')
    vi.unstubAllGlobals()
  })

  it('links the API docs on the public demo', async () => {
    expect(docsLink(await mountApp(true)).exists()).toBe(true)
  })

  it('hides the API docs link in a real deployment', async () => {
    expect(docsLink(await mountApp(false)).exists()).toBe(false)
  })
})
