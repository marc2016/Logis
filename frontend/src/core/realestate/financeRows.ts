import type { FinanceItem } from './api'

/**
 * A unique row id per item. A statement contributes commission and cleaning per line with the statement as source,
 * so the same id can occur more than once; repeats get a counter.
 */
export function financeRowIds(items: FinanceItem[]): Map<FinanceItem, string> {
  const seen = new Map<string, number>()
  const ids = new Map<FinanceItem, string>()
  for (const i of items) {
    const base = `${i.sourceType}-${i.sourceId}-${i.kind}-${i.label}-${i.unitId ?? 0}`
    const n = seen.get(base) ?? 0
    seen.set(base, n + 1)
    ids.set(i, n === 0 ? base : `${base}-${n}`)
  }
  return ids
}
