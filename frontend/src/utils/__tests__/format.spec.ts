import { describe, expect, it } from 'vitest'
import { formatBytes, formatDate, formatMoney, todayIso } from '../format'

describe('format', () => {
  it('formats amounts as dollars with cents', () => {
    expect(formatMoney(1450)).toBe('$1,450.00')
    expect(formatMoney(620.5)).toBe('$620.50')
  })

  it('formats file sizes the way people read them', () => {
    expect(formatBytes(512)).toBe('512 B')
    expect(formatBytes(839_680)).toBe('820 KB')
    expect(formatBytes(2_516_582)).toBe('2.4 MB')
  })

  it('formats a calendar date without shifting it a day', () => {
    expect(formatDate('2026-03-01')).toBe('Mar 1, 2026')
  })
})

describe('todayIso', () => {
  /** A moment as seen from a time zone `offsetMinutes` ahead of UTC. */
  function inZone(utc: string, offsetMinutes: number): Date {
    const date = new Date(utc)
    date.getTimezoneOffset = () => -offsetMinutes
    return date
  }

  it('gives the local date where it is already tomorrow in UTC terms', () => {
    // 07:30 on Dec 3 in Singapore is still Dec 2 in UTC
    expect(todayIso(inZone('2026-12-02T23:30:00Z', 8 * 60))).toBe('2026-12-03')
  })

  it('gives the local date where it is still yesterday', () => {
    // 19:00 on Dec 2 in New York is already Dec 3 in UTC
    expect(todayIso(inZone('2026-12-03T00:00:00Z', -5 * 60))).toBe('2026-12-02')
  })
})
