import { beforeEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { Claim, ClaimSorting } from '@/api/claims'
import ClaimTable from '../ClaimTable.vue'

const claim: Claim = {
  id: '1',
  reference: 'CLM-000001',
  type: 'AUTO',
  status: 'SUBMITTED',
  incidentDate: '2026-11-01',
  description: 'Hail storm cracked the windscreen.',
  amountClaimed: 750,
  customer: { id: 'c', fullName: 'Demo Customer', email: 'customer@example.com' },
  reviewer: null,
  createdAt: '2026-11-02T10:00:00Z',
  updatedAt: '2026-11-02T10:00:00Z',
}

function mountTable(props: { sort?: ClaimSorting; showReviewer?: boolean }) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: {} }],
  })
  return mount(ClaimTable, { props: { claims: [claim], ...props }, global: { plugins: [router] } })
}

describe('ClaimTable sorting', () => {
  beforeEach(() => setActivePinia(createPinia()))

  it('shows plain headers when the list is not sortable', () => {
    const wrapper = mountTable({})
    expect(wrapper.find('[data-test^="sort-"]').exists()).toBe(false)
    expect(wrapper.find('th[aria-sort]').exists()).toBe(false)
  })

  it('marks the sorted column for screen readers', () => {
    const wrapper = mountTable({ sort: { by: 'AMOUNT', direction: 'ASC' } })
    expect(
      wrapper.get('[data-test="sort-AMOUNT"]').element.closest('th')!.getAttribute('aria-sort'),
    ).toBe('ascending')
    expect(
      wrapper.get('[data-test="sort-TYPE"]').element.closest('th')!.getAttribute('aria-sort'),
    ).toBe('none')
  })

  it('sorts a new column in its most useful direction first', async () => {
    const wrapper = mountTable({ sort: { by: 'SUBMITTED', direction: 'DESC' } })

    await wrapper.get('[data-test="sort-AMOUNT"]').trigger('click')
    await wrapper.get('[data-test="sort-REFERENCE"]').trigger('click')

    expect(wrapper.emitted('sort')).toEqual([
      [{ by: 'AMOUNT', direction: 'DESC' }],
      [{ by: 'REFERENCE', direction: 'ASC' }],
    ])
  })

  it('flips the direction when the sorted column is clicked again', async () => {
    const wrapper = mountTable({ sort: { by: 'AMOUNT', direction: 'DESC' } })

    await wrapper.get('[data-test="sort-AMOUNT"]').trigger('click')

    expect(wrapper.emitted('sort')).toEqual([[{ by: 'AMOUNT', direction: 'ASC' }]])
  })

  it('offers the reviewer column only when it is shown', () => {
    expect(
      mountTable({ sort: { by: 'SUBMITTED', direction: 'DESC' } })
        .find('[data-test="sort-REVIEWER"]')
        .exists(),
    ).toBe(false)
    expect(
      mountTable({ sort: { by: 'SUBMITTED', direction: 'DESC' }, showReviewer: true })
        .find('[data-test="sort-REVIEWER"]')
        .exists(),
    ).toBe(true)
  })
})
