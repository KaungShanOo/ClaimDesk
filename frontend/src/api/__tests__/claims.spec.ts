import { describe, expect, it } from 'vitest'
import { claimExportPath, claimQuery } from '../claims'
import { fileName } from '../http'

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

describe('claimExportPath', () => {
  it('keeps the filters and sort but not the page', () => {
    expect(
      claimExportPath({
        status: 'REJECTED',
        search: ' ana@example.com ',
        mine: true,
        sort: { by: 'AMOUNT', direction: 'ASC' },
        page: 3,
      }),
    ).toBe(
      '/claims/export?status=REJECTED&search=ana%40example.com&mine=true&sort=AMOUNT&direction=ASC',
    )
  })

  it('exports everything when nothing is filtered', () => {
    expect(claimExportPath({ page: 2 })).toBe('/claims/export')
  })
})

describe('fileName', () => {
  it('reads the name from Content-Disposition, quoted or not', () => {
    expect(fileName('attachment; filename="claims-2026-12-02.csv"')).toBe('claims-2026-12-02.csv')
    expect(fileName('attachment; filename=claims.csv')).toBe('claims.csv')
  })

  it('prefers the encoded name, wherever it comes in the header', () => {
    expect(
      fileName(`attachment; filename*=UTF-8''r%C3%A9sum%C3%A9.csv; filename="resume.csv"`),
    ).toBe('résumé.csv')
    expect(
      fileName(`attachment; filename="resume.csv"; filename*=UTF-8''r%C3%A9sum%C3%A9.csv`),
    ).toBe('résumé.csv')
  })

  it('never takes the encoded form for the plain name', () => {
    expect(fileName(`attachment; filename*=UTF-8''claims.csv`)).toBe('claims.csv')
  })

  it('falls back to the plain name when the encoded one is malformed', () => {
    expect(fileName(`attachment; filename*=UTF-8''bad%E0%A4%A; filename="claims.csv"`)).toBe(
      'claims.csv',
    )
  })

  it('gives nothing when there is no name', () => {
    expect(fileName(null)).toBeUndefined()
    expect(fileName('attachment')).toBeUndefined()
  })
})
