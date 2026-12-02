import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import EditClaimView from '../EditClaimView.vue'

const claim = {
  id: 'c1',
  reference: 'CLM-000007',
  type: 'PROPERTY',
  status: 'SUBMITTED',
  incidentDate: '2026-11-28',
  description: 'A burst pipe flooded the kitchen floor overnight.',
  amountClaimed: 3200,
  customer: { id: 'u1', fullName: 'Ana Lee', email: 'ana@example.com' },
  createdAt: '2026-11-29T10:00:00Z',
  updatedAt: '2026-11-29T10:00:00Z',
  history: [],
  documents: [],
  nextStatuses: [],
  editable: true,
}

/** Answers each fetch call with the next reply in order. */
function fetchSequence(...replies: { status: number; body?: unknown }[]) {
  const queue = [...replies]
  return vi.fn<(url: string, init?: RequestInit) => Promise<unknown>>().mockImplementation(() => {
    const reply = queue.shift() ?? { status: 500 }
    return Promise.resolve({
      ok: reply.status < 400,
      status: reply.status,
      json: () => Promise.resolve(reply.body ?? {}),
    })
  })
}

async function mountView() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/claims/:id/edit', component: EditClaimView, props: true },
      { path: '/claims/:id', component: { template: '<div>claim</div>' } },
    ],
  })
  await router.push('/claims/c1/edit')
  const wrapper = mount(EditClaimView, { props: { id: 'c1' }, global: { plugins: [router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('EditClaimView', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('starts from the claim as it is, saves the changes and opens the claim', async () => {
    const fetch = fetchSequence({ status: 200, body: claim }, { status: 200, body: claim })
    vi.stubGlobal('fetch', fetch)
    const { wrapper, router } = await mountView()

    expect((wrapper.get('[data-test="type"]').element as HTMLSelectElement).value).toBe('PROPERTY')
    expect((wrapper.get('input[type="number"]').element as HTMLInputElement).value).toBe('3200')

    await wrapper.get('input[type="number"]').setValue('2950.75')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const [url, init] = fetch.mock.calls[1]!
    expect(url).toBe('/api/claims/c1')
    expect(init).toMatchObject({ method: 'PUT' })
    expect(JSON.parse(init!.body as string)).toEqual({
      type: 'PROPERTY',
      incidentDate: '2026-11-28',
      amountClaimed: 2950.75,
      description: 'A burst pipe flooded the kitchen floor overnight.',
    })
    expect(router.currentRoute.value.path).toBe('/claims/c1')
  })

  it('explains that a claim under review can no longer be changed', async () => {
    vi.stubGlobal(
      'fetch',
      fetchSequence({ status: 200, body: { ...claim, status: 'IN_REVIEW', editable: false } }),
    )
    const { wrapper } = await mountView()

    expect(wrapper.get('[data-test="locked"]').text()).toContain("can't be changed any more")
    expect(wrapper.find('form').exists()).toBe(false)
  })
})
