import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ClaimActions from '../ClaimActions.vue'
import type { ClaimDetail, ClaimStatus } from '@/api/claims'

function claimWith(
  status: ClaimStatus,
  nextStatuses: ClaimStatus[],
  extra: Partial<ClaimDetail> = {},
): ClaimDetail {
  return {
    id: 'c1',
    reference: 'CLM-000001',
    type: 'AUTO',
    status,
    incidentDate: '2026-11-28',
    description: 'Rear-ended at a red light on the way to work.',
    amountClaimed: 1450,
    customer: { id: 'u1', fullName: 'Ana Lee', email: 'ana@example.com' },
    reviewer: null,
    createdAt: '2026-11-29T10:00:00Z',
    updatedAt: '2026-11-29T10:00:00Z',
    history: [],
    documents: [],
    nextStatuses,
    canTakeOver: false,
    editable: false,
    ...extra,
  }
}

function respond(status: number, body: unknown) {
  return vi
    .fn<() => Promise<unknown>>()
    .mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body) })
}

describe('ClaimActions', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('offers only "Start review" for a submitted claim', () => {
    const wrapper = mount(ClaimActions, { props: { claim: claimWith('SUBMITTED', ['IN_REVIEW']) } })

    expect(wrapper.find('[data-test="start-review"]').exists()).toBe(true)
    expect(wrapper.find('[data-test="approve"]').exists()).toBe(false)
  })

  it('asks for a reason before rejecting, without calling the server', async () => {
    const fetch = respond(200, {})
    vi.stubGlobal('fetch', fetch)
    const wrapper = mount(ClaimActions, {
      props: { claim: claimWith('IN_REVIEW', ['APPROVED', 'REJECTED']) },
    })

    await wrapper.get('[data-test="reject"]').trigger('click')

    expect(wrapper.get('[data-test="note-error"]').text()).toContain('reason')
    expect(fetch).not.toHaveBeenCalled()
  })

  it('sends the decision with the note and passes on the updated claim', async () => {
    const updated = claimWith('APPROVED', [])
    const fetch = respond(200, updated)
    vi.stubGlobal('fetch', fetch)
    const wrapper = mount(ClaimActions, {
      props: { claim: claimWith('IN_REVIEW', ['APPROVED', 'REJECTED']) },
    })

    await wrapper.get('[data-test="note"]').setValue('Receipts check out.')
    await wrapper.get('[data-test="approve"]').trigger('click')
    await flushPromises()

    const [url, init] = fetch.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/claims/c1/transitions')
    expect(JSON.parse(init.body as string)).toEqual({
      status: 'APPROVED',
      note: 'Receipts check out.',
    })
    expect(wrapper.emitted('updated')?.[0]).toEqual([updated])
  })

  it('shows the conflict message when someone else already decided', async () => {
    vi.stubGlobal(
      'fetch',
      respond(409, { detail: "A claim that is approved can't be moved to rejected" }),
    )
    const wrapper = mount(ClaimActions, {
      props: { claim: claimWith('IN_REVIEW', ['APPROVED', 'REJECTED']) },
    })

    await wrapper.get('[data-test="note"]').setValue('Not covered')
    await wrapper.get('[data-test="reject"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-test="action-error"]').text()).toBe(
      "A claim that is approved can't be moved to rejected",
    )
  })

  it("shows who is reviewing another adjuster's claim and lets them take it over", async () => {
    const reviewing = claimWith('IN_REVIEW', [], {
      reviewer: { id: 'a1', fullName: 'Kim Park' },
      canTakeOver: true,
    })
    const taken = claimWith('IN_REVIEW', ['APPROVED', 'REJECTED'], {
      reviewer: { id: 'a2', fullName: 'Sam Lee' },
    })
    const fetch = respond(200, taken)
    vi.stubGlobal('fetch', fetch)
    const wrapper = mount(ClaimActions, { props: { claim: reviewing } })

    expect(wrapper.get('[data-test="reviewed-by"]').text()).toContain(
      'Kim Park is reviewing this claim',
    )
    expect(wrapper.find('[data-test="approve"]').exists()).toBe(false)

    await wrapper.get('[data-test="take-over"]').trigger('click')
    await flushPromises()

    const [url, init] = fetch.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/claims/c1/take-over')
    expect(init.method).toBe('POST')
    expect(wrapper.emitted('updated')?.[0]).toEqual([taken])
  })
})
