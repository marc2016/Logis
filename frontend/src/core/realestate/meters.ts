import { useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '@/lib/api'

export type MeterKind = 'HEAT' | 'HOT_WATER' | 'COLD_WATER' | 'ELECTRICITY'
export type MeterMeasure = 'KWH' | 'CUBIC_METRES' | 'UNITS'

export const meterKindLabel: Record<MeterKind, string> = {
  HEAT: 'Heizung',
  HOT_WATER: 'Warmwasser',
  COLD_WATER: 'Kaltwasser',
  ELECTRICITY: 'Strom',
}

export const measureLabel: Record<MeterMeasure, string> = { KWH: 'kWh', CUBIC_METRES: 'm³', UNITS: 'Einheiten' }

export const READING_DOCUMENT_TYPE = 'realestate.reading'

export interface MeterReading {
  id: number
  date: string
  /** „48.250“ */
  value: string
  /** To the reading before; null for the first. */
  consumption: string | null
}

export interface Meter {
  id: number
  unitId: number | null
  kind: MeterKind
  number: string
  measure: MeterMeasure
  note: string | null
  archived: boolean
  canEdit: boolean
  version: number
  /** Newest first. */
  readings: MeterReading[]
}

export const meterKeys = { list: (propertyId: number) => ['meters', propertyId] as const }

export function useMeters(propertyId: number) {
  return useQuery({ queryKey: meterKeys.list(propertyId), queryFn: () => api<Meter[]>(`/api/properties/${propertyId}/meters`) })
}

export function useInvalidateMeters(propertyId: number) {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: meterKeys.list(propertyId) })
}

/** „48,25“ or „1.234,5“ -> „48.25“ / „1234.5“; up to three decimals; null if invalid. */
export function parseReading(input: string): string | null {
  const text = input.trim().replace(/\s/g, '')
  const match = /^(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,3}))?$/.exec(text)
  if (!match) return null
  const whole = match[1].replace(/\./g, '')
  return match[2] ? `${whole}.${match[2]}` : whole
}

const numberFormat = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 3 })

/** „48.250“ -> „48,25“ */
export function formatReading(value: string, measure: MeterMeasure) {
  return `${numberFormat.format(Number(value))} ${measureLabel[measure]}`
}
