import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import ClaimDetailView from '../ClaimDetailView.vue'
import ClaimDocuments from '@/components/claims/ClaimDocuments.vue'

const ana = { fullName: 'Ana Lee', role: 'CUSTOMER' }

const submitted = {
  id: 'e1',
  kind: 'STATUS_CHANGED',
  fromStatus: null,
  toStatus: 'SUBMITTED',
  note: null,
  actor: ana,
  at: '2026-11-29T10:00:00Z',
}

const receipt = {
  id: 'a1',
  fileName: 'receipt.pdf',
  contentType: 'application/pdf',
  sizeBytes: 2048,
  uploadedBy: 'Ana Lee',
  uploadedAt: '2026-11-30T10:00:00Z',
  thumbnailUrl: null,
}

const claim = {
  id: 'c1',
  reference: 'CLM-000007',
  type: 'PROPERTY',
  status: 'SUBMITTED',
  incidentDate: '2026-11-28',
  description: 'A burst pipe flooded the kitchen floor overnight.',
  amountClaimed: 3200,
  customer: { id: 'u1', fullName: 'Ana Lee', email: 'ana@example.com' },
  reviewer: null,
  createdAt: '2026-11-29T10:00:00Z',
  updatedAt: '2026-11-29T10:00:00Z',
  history: [submitted],
  documents: [],
  nextStatuses: [],
  canTakeOver: false,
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
      // A fresh copy each time, like a real response, so the page never changes the test data
      json: () => Promise.resolve(structuredClone(reply.body ?? {})),
    })
  })
}

async function mountView() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/claims/:id', component: ClaimDetailView, props: true },
      { path: '/:other(.*)', component: { template: '<div />' } },
    ],
  })
  await router.push('/claims/c1')
  const wrapper = mount(ClaimDetailView, { props: { id: 'c1' }, global: { plugins: [router] } })
  await flushPromises()
  return wrapper
}

const historyText = (wrapper: Awaited<ReturnType<typeof mountView>>) => wrapper.get('ol').text()

describe('ClaimDetailView', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('shows an added document in the history straight away', async () => {
    const added = {
      id: 'e2',
      kind: 'DOCUMENT_ADDED',
      fromStatus: 'SUBMITTED',
      toStatus: 'SUBMITTED',
      note: 'receipt.pdf',
      actor: ana,
      at: '2026-11-30T10:00:00Z',
    }
    const fetch = fetchSequence(
      { status: 200, body: claim },
      { status: 200, body: { ...claim, documents: [receipt], history: [submitted, added] } },
    )
    vi.stubGlobal('fetch', fetch)
    const wrapper = await mountView()
    expect(historyText(wrapper)).not.toContain('Document added')

    wrapper.getComponent(ClaimDocuments).vm.$emit('uploaded', receipt)
    await flushPromises()

    expect(fetch).toHaveBeenCalledTimes(2)
    expect(fetch.mock.calls[1]![0]).toBe('/api/claims/c1')
    expect(historyText(wrapper)).toContain('Document added')
    expect(historyText(wrapper)).toContain('receipt.pdf')
    expect(wrapper.text()).toContain('receipt.pdf')
  })

  it('shows a removed document in the history straight away', async () => {
    const removed = {
      id: 'e3',
      kind: 'DOCUMENT_REMOVED',
      fromStatus: 'SUBMITTED',
      toStatus: 'SUBMITTED',
      note: 'receipt.pdf',
      actor: ana,
      at: '2026-11-30T11:00:00Z',
    }
    vi.stubGlobal(
      'fetch',
      fetchSequence(
        { status: 200, body: { ...claim, documents: [receipt] } },
        { status: 200, body: { ...claim, history: [submitted, removed] } },
      ),
    )
    const wrapper = await mountView()

    wrapper.getComponent(ClaimDocuments).vm.$emit('removed', 'a1')
    await flushPromises()

    expect(historyText(wrapper)).toContain('Document removed')
    expect(wrapper.text()).toContain('No documents yet.')
  })

  it('keeps the new document showing if reloading the claim fails', async () => {
    vi.stubGlobal('fetch', fetchSequence({ status: 200, body: claim }, { status: 500 }))
    const wrapper = await mountView()

    wrapper.getComponent(ClaimDocuments).vm.$emit('uploaded', receipt)
    await flushPromises()

    expect(wrapper.text()).toContain('receipt.pdf')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })
})
