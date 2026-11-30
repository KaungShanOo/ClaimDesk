import { describe, expect, it } from 'vitest'
import { formatDate, formatMoney } from '../format'

describe('format', () => {
  it('formats amounts as dollars with cents', () => {
    expect(formatMoney(1450)).toBe('$1,450.00')
    expect(formatMoney(620.5)).toBe('$620.50')
  })

  it('formats a calendar date without shifting it a day', () => {
    expect(formatDate('2026-03-01')).toBe('Mar 1, 2026')
  })
})
