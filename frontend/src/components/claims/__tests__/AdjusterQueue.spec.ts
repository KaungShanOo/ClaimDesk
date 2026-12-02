import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import AdjusterQueue from '../AdjusterQueue.vue'

const emptyPage = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }
const summary = { submitted: 1, inReview: 0, waitingTooLong: 0, waitingAlertDays: 2 }

function stubServer() {
  const fetch = vi.fn<(url: string) => Promise<unknown>>((url) =>
    Promise.resolve({
      ok: true,
      status: 200,
      json: () => Promise.resolve(url.includes('/summary') ? summary : emptyPage),
    }),
  )
  vi.stubGlobal('fetch', fetch)
  return {
    listCalls: () => fetch.mock.calls.filter(([url]) => !url.includes('/summary')).length,
    summaryCalls: () => fetch.mock.calls.filter(([url]) => url.includes('/summary')).length,
  }
}

async function mountQueue(path = '/') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: AdjusterQueue }],
  })
  await router.push(path)
  const wrapper = mount(AdjusterQueue, { global: { plugins: [router] } })
  await flushPromises()
  return wrapper
}

const listUrls = () =>
  vi
    .mocked(globalThis.fetch)
    .mock.calls.map(([url]) => String(url))
    .filter((url) => !url.includes('/summary'))

function setVisibility(state: 'visible' | 'hidden') {
  Object.defineProperty(document, 'visibilityState', { value: state, configurable: true })
  document.dispatchEvent(new Event('visibilitychange'))
}

enableAutoUnmount(afterEach)

describe('AdjusterQueue refreshing', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.useFakeTimers({ toFake: ['Date'] })
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('fetches the latest claims and counts when Search is pressed with unchanged filters', async () => {
    const server = stubServer()
    const wrapper = await mountQueue()
    expect(server.listCalls()).toBe(1)
    expect(server.summaryCalls()).toBe(1)

    vi.setSystemTime(Date.now() + 6_000)
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(server.listCalls()).toBe(2)
    expect(server.summaryCalls()).toBe(2)
  })

  it('ignores repeated Search clicks within a few seconds of a load', async () => {
    const server = stubServer()
    const wrapper = await mountQueue()

    for (let click = 0; click < 10; click++) await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(server.listCalls()).toBe(1)
  })

  it('disables Search while claims are loading', async () => {
    stubServer()
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/', component: AdjusterQueue }],
    })
    await router.push('/')
    const wrapper = mount(AdjusterQueue, { global: { plugins: [router] } })

    const button = wrapper.get('button[type="submit"]')
    expect(button.attributes('disabled')).toBeDefined()
    expect(button.text()).toBe('Loading…')

    await flushPromises()
    expect(button.attributes('disabled')).toBeUndefined()
    expect(button.text()).toBe('Search')
  })

  it('refreshes the counts when the filters change', async () => {
    const server = stubServer()
    const wrapper = await mountQueue()

    await wrapper.get('[data-test="tile-submitted"]').trigger('click')
    await flushPromises()

    expect(server.listCalls()).toBe(2)
    expect(server.summaryCalls()).toBe(2)
  })

  it('refreshes when the adjuster returns to the tab, unless it loaded moments ago', async () => {
    const server = stubServer()
    await mountQueue()

    setVisibility('visible')
    await flushPromises()
    expect(server.listCalls()).toBe(1)

    vi.setSystemTime(Date.now() + 31_000)
    setVisibility('hidden')
    setVisibility('visible')
    await flushPromises()
    expect(server.listCalls()).toBe(2)
    expect(server.summaryCalls()).toBe(2)
  })

  it('lists only the claims the adjuster reviews when "Only claims I review" is ticked', async () => {
    stubServer()
    const wrapper = await mountQueue()
    const fetch = vi.mocked(globalThis.fetch)

    await wrapper.get('[data-test="mine"]').setValue(true)
    await flushPromises()

    const lists = fetch.mock.calls
      .map(([url]) => String(url))
      .filter((url) => !url.includes('/summary'))
    expect(lists[lists.length - 1]).toContain('mine=true')
    expect((wrapper.get('[data-test="mine"]').element as HTMLInputElement).checked).toBe(true)
  })

  it('asks the server for the sort in the URL', async () => {
    stubServer()
    await mountQueue('/?sort=AMOUNT&direction=ASC')

    expect(listUrls()[0]).toContain('sort=AMOUNT&direction=ASC')
  })

  it('falls back to newest first for an unknown sort in the URL', async () => {
    stubServer()
    await mountQueue('/?sort=description')

    expect(listUrls()[0]).not.toContain('sort=')
  })
})
