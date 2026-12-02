import { describe, expect, it } from 'vitest'
import { claimQuery } from '../claims'

describe('claimQuery', () => {
  it('includes only the filters that are set', () => {
    expect(claimQuery({ status: 'APPROVED', search: '  ' })).toBe('status=APPROVED&size=20')
  })

  it('trims the search and keeps the page', () => {
    expect(claimQuery({ type: 'AUTO', search: ' CLM-000004 ', page: 2 })).toBe(
      'type=AUTO&search=CLM-000004&page=2&size=20',
    )
  })

  it('adds the sort column and direction when sorted', () => {
    expect(claimQuery({ sort: { by: 'AMOUNT', direction: 'ASC' }, page: 1 })).toBe(
      'sort=AMOUNT&direction=ASC&page=1&size=20',
    )
  })
})
