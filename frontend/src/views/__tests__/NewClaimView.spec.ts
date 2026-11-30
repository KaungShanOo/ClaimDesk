import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createRouter, createMemoryHistory } from 'vue-router'
import NewClaimView from '../NewClaimView.vue'

function respond(status: number, body: unknown) {
  return vi
    .fn<() => Promise<unknown>>()
    .mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body) })
}

async function mountView() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/claims/new', component: NewClaimView },
      { path: '/claims/:id', component: { template: '<div>claim</div>' } },
      { path: '/dashboard', component: { template: '<div>dashboard</div>' } },
    ],
  })
  await router.push('/claims/new')
  const wrapper = mount(NewClaimView, { global: { plugins: [router] } })
  return { wrapper, router }
}

describe('NewClaimView', () => {
  beforeEach(() => {
    vi.unstubAllGlobals()
    setActivePinia(createPinia())
  })

  it('shows each problem the server reports under its field', async () => {
    vi.stubGlobal(
      'fetch',
      respond(400, {
        detail: 'Some fields are invalid',
        errors: {
          amountClaimed: 'must be greater than 0',
          description: 'must be between 20 and 2000 characters',
        },
      }),
    )
    const { wrapper } = await mountView()

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('must be greater than 0')
    expect(wrapper.text()).toContain('must be between 20 and 2000 characters')
    expect(wrapper.find('[data-test="form-error"]').exists()).toBe(false)
  })

  it('opens the new claim after it is submitted', async () => {
    const fetch = respond(201, { id: 'abc-123' })
    vi.stubGlobal('fetch', fetch)
    const { wrapper, router } = await mountView()

    await wrapper.get('[data-test="type"]').setValue('TRAVEL')
    await wrapper.get('input[type="number"]').setValue('620.50')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const sent = JSON.parse(
      (fetch.mock.calls[0] as unknown as [string, RequestInit])[1].body as string,
    )
    expect(sent).toMatchObject({ type: 'TRAVEL', amountClaimed: 620.5 })
    expect(router.currentRoute.value.path).toBe('/claims/abc-123')
  })
})
