import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import HomeView from '../HomeView.vue'

describe('HomeView', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('shows the API as up when /api/ping succeeds', async () => {
    vi.stubGlobal('fetch', vi.fn<() => Promise<unknown>>().mockResolvedValue({ ok: true }))
    const wrapper = mount(HomeView)
    await flushPromises()
    expect(wrapper.get('[data-test="api-status"]').text()).toBe('API is up')
  })

  it('shows the API as unreachable when the request fails', async () => {
    vi.stubGlobal('fetch', vi.fn<() => Promise<unknown>>().mockRejectedValue(new Error('offline')))
    const wrapper = mount(HomeView)
    await flushPromises()
    expect(wrapper.get('[data-test="api-status"]').text()).toBe('API is unreachable')
  })
})
