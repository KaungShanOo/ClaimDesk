import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import CustomerClaimActions from '../CustomerClaimActions.vue'
import type { ClaimDetail } from '@/api/claims'

const claim: ClaimDetail = {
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
  history: [],
  documents: [],
  nextStatuses: [],
  canTakeOver: false,
  editable: true,
}

function respond(status: number, body?: unknown) {
  return vi
    .fn<(url: string, init?: RequestInit) => Promise<unknown>>()
    .mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body ?? {}) })
}

async function mountActions() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/claims/:id', component: { template: '<div>claim</div>' } },
      { path: '/claims/:id/edit', component: { template: '<div>edit</div>' } },
      { path: '/dashboard', component: { template: '<div>dashboard</div>' } },
    ],
  })
  await router.push('/claims/c1')
  const wrapper = mount(CustomerClaimActions, { props: { claim }, global: { plugins: [router] } })
  return { wrapper, router }
}

describe('CustomerClaimActions', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('links to the edit page', async () => {
    const { wrapper } = await mountActions()

    expect(wrapper.get('[data-test="edit"]').attributes('href')).toBe('/claims/c1/edit')
  })

  it('asks before deleting, then deletes and goes back to the claim list', async () => {
    const fetch = respond(204)
    vi.stubGlobal('fetch', fetch)
    const { wrapper, router } = await mountActions()

    await wrapper.get('[data-test="delete"]').trigger('click')
    expect(fetch).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain("Delete CLM-000007 and its documents? This can't be undone.")

    await wrapper.get('[data-test="confirm-delete"]').trigger('click')
    await flushPromises()

    expect(fetch.mock.calls[0]![0]).toBe('/api/claims/c1')
    expect(fetch.mock.calls[0]![1]).toMatchObject({ method: 'DELETE' })
    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it("shows the server's reason when the claim can't be deleted any more", async () => {
    vi.stubGlobal(
      'fetch',
      respond(409, {
        detail: 'A claim can be deleted only before review starts, and this claim is in review',
      }),
    )
    const { wrapper, router } = await mountActions()

    await wrapper.get('[data-test="delete"]').trigger('click')
    await wrapper.get('[data-test="confirm-delete"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-test="delete-error"]').text()).toContain('this claim is in review')
    expect(router.currentRoute.value.path).toBe('/claims/c1')
  })
})
