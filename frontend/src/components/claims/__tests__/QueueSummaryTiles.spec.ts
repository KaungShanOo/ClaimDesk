import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import QueueSummaryTiles from '../QueueSummaryTiles.vue'

function respond(status: number, body: unknown) {
  return vi
    .fn<(url: string) => Promise<unknown>>()
    .mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body) })
}

const summary = (waitingTooLong: number) => ({
  submitted: 7,
  inReview: 3,
  waitingTooLong,
  waitingAlertDays: 2,
})

async function mountTiles(active?: 'SUBMITTED' | 'IN_REVIEW') {
  const wrapper = mount(QueueSummaryTiles, { props: { active } })
  await flushPromises()
  return wrapper
}

describe('QueueSummaryTiles', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('shows how many claims are new and in review', async () => {
    const fetch = respond(200, summary(0))
    vi.stubGlobal('fetch', fetch)
    const wrapper = await mountTiles()

    expect(fetch.mock.calls[0]![0]).toBe('/api/claims/summary')
    expect(wrapper.get('[data-test="tile-submitted"]').text()).toContain('7')
    expect(wrapper.get('[data-test="tile-in-review"]').text()).toContain('3')
    expect(wrapper.find('[data-test="waiting-too-long"]').exists()).toBe(false)
  })

  it('flags new claims that have waited too long', async () => {
    vi.stubGlobal('fetch', respond(200, summary(4)))
    const wrapper = await mountTiles()

    expect(wrapper.get('[data-test="waiting-too-long"]').text()).toBe('4 waiting more than 2 days')
  })

  it('filters the queue by the status of the tile clicked, and marks it selected', async () => {
    vi.stubGlobal('fetch', respond(200, summary(0)))
    const wrapper = await mountTiles('IN_REVIEW')

    await wrapper.get('[data-test="tile-submitted"]').trigger('click')

    expect(wrapper.emitted('filter')?.[0]).toEqual(['SUBMITTED'])
    expect(wrapper.get('[data-test="tile-in-review"]').attributes('aria-pressed')).toBe('true')
    expect(wrapper.get('[data-test="tile-submitted"]').attributes('aria-pressed')).toBe('false')
  })

  it('stays out of the way if the counts cannot load', async () => {
    vi.stubGlobal('fetch', respond(500, {}))
    const wrapper = await mountTiles()

    expect(wrapper.find('[data-test="queue-summary"]').exists()).toBe(false)
  })
})
