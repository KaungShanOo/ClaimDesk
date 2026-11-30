import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import HomeView from '../HomeView.vue'
import { resetServerStatus, useServer } from '@/composables/useServer'

const router = createRouter({
  history: createMemoryHistory(),
  routes: [
    { path: '/', component: HomeView },
    { path: '/login', component: HomeView },
  ],
})

describe('HomeView server status', () => {
  beforeEach(() => {
    resetServerStatus()
    vi.useFakeTimers()
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('shows the server as up when it answers straight away', async () => {
    vi.stubGlobal('fetch', vi.fn<() => Promise<unknown>>().mockResolvedValue({ ok: true }))
    const wrapper = mount(HomeView, { global: { plugins: [router] } })

    await useServer().wakeServer()
    await flushPromises()

    expect(wrapper.get('[data-test="api-status"]').text()).toBe('Server is up')
  })

  it('explains the wait while a sleeping server wakes up, then shows it as up', async () => {
    // Asleep for the first two pings, then awake
    const fetch = vi
      .fn<() => Promise<unknown>>()
      .mockRejectedValueOnce(new Error('timeout'))
      .mockRejectedValueOnce(new Error('timeout'))
      .mockResolvedValue({ ok: true })
    vi.stubGlobal('fetch', fetch)
    const wrapper = mount(HomeView, { global: { plugins: [router] } })

    const done = useServer().wakeServer()
    await vi.advanceTimersByTimeAsync(100)
    expect(wrapper.get('[data-test="api-status"]').text()).toBe('Waking up the server…')

    await vi.advanceTimersByTimeAsync(10_000)
    await done
    expect(wrapper.get('[data-test="api-status"]').text()).toBe('Server is up')
    expect(fetch).toHaveBeenCalledTimes(3)
  })

  it('gives up after a few minutes and says so', async () => {
    vi.stubGlobal('fetch', vi.fn<() => Promise<unknown>>().mockRejectedValue(new Error('down')))
    const wrapper = mount(HomeView, { global: { plugins: [router] } })

    const done = useServer().wakeServer()
    await vi.advanceTimersByTimeAsync(400_000)
    await done

    expect(wrapper.get('[data-test="api-status"]').text()).toBe("Server isn't responding")
  })
})
