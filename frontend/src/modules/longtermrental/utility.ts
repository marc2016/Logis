import { useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '@/lib/api'
import type { CostAllocation } from '@/core/realestate/api'

export const UTILITY_STATEMENTS = '/api/longtermrental/utility-statements'
export const UTILITY_LIST = '/dauervermietung/nebenkosten'

export function utilityStatementPath(id: number) {
  return `${UTILITY_LIST}/${id}`
}

export type UtilityState = 'DRAFT' | 'SETTLED'

export interface UtilityStatementSummary {
  id: number
  propertyId: number
  propertyName: string
  periodFrom: string
  periodTo: string
  /** „2027“ for a calendar year. */
  periodLabel: string
  state: UtilityState
  settledOn: string | null
  canEdit: boolean
}

export interface UtilityCost {
  costId: number
  date: string
  label: string
  amount: string
  allocation: CostAllocation
  unitId: number | null
  unitName: string | null
  ownerShare: string
  meterKind: 'HEAT' | 'HOT_WATER' | 'COLD_WATER' | 'ELECTRICITY' | null
  baseShare: number | null
}

export interface UtilityResult {
  tenancyId: number
  unitId: number
  unitName: string
  tenants: string[]
  startDate: string
  endDate: string | null
  occupants: number | null
  days: number
  /** Cost id to the tenancy's share. */
  shares: Record<string, string>
  share: string
  advances: string
  /** Positive: additional payment; negative: credit. */
  result: string
  documentId: number | null
  /** Last mailing of the PDF; addresses only for editors. */
  sentAt: string | null
  sentTo: string | null
  /** Tenant addresses the PDF goes to (editors only). */
  emails: string[]
  /** Tenants without an address (editors only). */
  withoutEmail: string[]
}

export interface UtilityStatement {
  id: number
  propertyId: number
  propertyName: string
  multiUnit: boolean
  periodFrom: string
  periodTo: string
  periodLabel: string
  state: UtilityState
  settledOn: string | null
  canEdit: boolean
  costs: UtilityCost[]
  results: UtilityResult[]
  missing: string[]
  /** Worth knowing, no reason not to settle (e.g. consumption split by days). */
  hints: string[]
}

export const utilityKeys = {
  all: ['longtermrental', 'utility'] as const,
  list: ['longtermrental', 'utility', 'list'] as const,
  properties: ['longtermrental', 'utility', 'properties'] as const,
  one: (id: number) => ['longtermrental', 'utility', id] as const,
}

export function useUtilityStatements() {
  return useQuery({ queryKey: utilityKeys.list, queryFn: () => api<UtilityStatementSummary[]>(UTILITY_STATEMENTS) })
}

/** Properties on which the user may start a statement. */
export function useUtilityProperties() {
  return useQuery({ queryKey: utilityKeys.properties, queryFn: () => api<{ id: number; name: string }[]>(`${UTILITY_STATEMENTS}/properties`) })
}

export function useUtilityStatement(id: number | null) {
  return useQuery({
    queryKey: utilityKeys.one(id ?? 0),
    queryFn: () => api<UtilityStatement>(`${UTILITY_STATEMENTS}/${id}`),
    enabled: id !== null,
    retry: false,
  })
}

/** Settling changes statements, rent accounts and tenancies (arrears, documents). */
export function useInvalidateUtility() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['longtermrental'] }),
      queryClient.invalidateQueries({ queryKey: ['documents'] }),
    ])
}

export function resultLabel(result: string) {
  const n = Number(result)
  return n > 0 ? 'Nachzahlung' : n < 0 ? 'Guthaben' : 'ausgeglichen'
}

export function abs(amount: string) {
  return amount.startsWith('-') ? amount.slice(1) : amount
}
