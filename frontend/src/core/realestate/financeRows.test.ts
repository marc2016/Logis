import { describe, expect, it } from 'vitest'
import type { FinanceItem } from './api'
import { financeRowIds } from './financeRows'

function item(overrides: Partial<FinanceItem>): FinanceItem {
  return {
    date: '2027-03-31', unitId: 5, unitName: 'Fewo', kind: 'EXPENSE', label: 'Provision', amount: '30.00',
    sourceType: 'vacationrental.statement', sourceId: 7, categoryName: null, counterparty: null, editable: false,
    allocation: null, ...overrides,
  } as FinanceItem
}

describe('financeRowIds', () => {
  it('gives two lines of the same statement different ids', () => {
    const a = item({})
    const b = item({ amount: '45.00' })
    const c = item({ label: 'Reinigung' })
    const ids = financeRowIds([a, b, c])
    expect(new Set(ids.values()).size).toBe(3)
    expect(ids.get(a)).toBe('vacationrental.statement-7-EXPENSE-Provision-5')
  })
})
