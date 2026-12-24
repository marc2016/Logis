import { useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '@/lib/api'
import type { ShareRole } from '@/core/ledger/api'

export type BookingStatus = 'PLANNED' | 'SETTLED' | 'CANCELLED'
export type ReviewState = 'NONE' | 'NEW' | 'CHANGE'

export const statusLabel: Record<BookingStatus, string> = {
  PLANNED: 'Geplant',
  SETTLED: 'Abgerechnet',
  CANCELLED: 'Storniert',
}

export const statusVariant = { PLANNED: 'outline', SETTLED: 'success', CANCELLED: 'secondary' } as const satisfies Record<BookingStatus, string>

/** Name is visible to everyone with access; the other fields only to editors (null otherwise). */
export interface Guest {
  name: string | null
  street: string | null
  postalCode: string | null
  city: string | null
  country: string | null
  phone: string | null
  email: string | null
}

export const EMPTY_GUEST: Guest = { name: null, street: null, postalCode: null, city: null, country: null, phone: null, email: null }

export interface UnitRef {
  id: number
  name: string
  propertyId: number
  propertyName: string
  propertyMultiUnit: boolean
}

/** A change proposed by a mail; null fields stay as they are. */
export interface BookingProposal {
  type: 'CHANGE' | 'CANCELLATION'
  arrival: string | null
  departure: string | null
  adults: number | null
  children: number | null
  pets: number | null
  expectedRent: string | null
  guest: Guest | null
}

/** An agency as shown on a booking. */
export interface AgencyRef {
  id: number
  name: string
  archived: boolean
}

/** An entry of the shared list of agencies; `bookingCount` only counts bookings the user can see. */
export interface Agency {
  id: number
  /** Address for mails from owners (change owner-use-request). */
  contactEmail: string | null
  name: string
  archived: boolean
  version: number
  aliases: { id: number; alias: string }[]
  bookingCount: number
  /** Only the sole users of an agency (and admins) may change it; it is shared reference data. */
  editable: boolean
}

/** A guest stay or the owner's own use of the unit („Eigenbelegung“). */
export type BookingKind = 'GUEST' | 'OWNER'

export const kindLabel: Record<BookingKind, string> = { GUEST: 'Gastbuchung', OWNER: 'Eigenbelegung' }

export interface Booking {
  id: number
  kind: BookingKind
  unit: UnitRef
  arrival: string
  departure: string
  nights: number
  externalRef: string | null
  adults: number
  children: number
  expectedRent: string | null
  status: BookingStatus
  statementId: number | null
  guest: Guest | null
  guestDeleted: boolean
  canEdit: boolean
  version: number
  agency: AgencyRef | null
  pets: number
  reviewState: ReviewState
  proposal: BookingProposal | null
  /** Free note, visible to everyone who sees the booking. */
  note: string | null
  /** Who stayed during an owner use; always empty for guest bookings. */
  labels: string[]
  /** Only on a single booking, empty below EDITOR. */
  sources?: SourceRef[]
  /** Where each field's current value was found, keyed by field (`arrival`, `guestName`, …). */
  locations?: Record<string, FieldLocation>
  /** Where the proposed values were found. */
  proposalLocations?: Record<string, FieldLocation>
}

export interface SourceRef {
  id: number
  /** The mail document the source was read from (change booking-source-original). */
  documentId: number
  kind: 'MAIL' | string
  label: string
  receivedAt: string | null
}

export interface FieldLocation {
  sourceId: number
  part: 'SUBJECT' | 'TEXT'
  start: number
  end: number
  sourceValue: string | null
  differs: boolean
}

export interface SourceText {
  id: number
  label: string
  sender: string | null
  receivedAt: string | null
  subject: string | null
  text: string
}

export interface BookingPage {
  items: Booking[]
  page: number
  size: number
  totalItems: number
}

export interface RentalUnit {
  id: number
  name: string
  propertyId: number
  propertyName: string
  propertyMultiUnit: boolean
  archived: boolean
  myRole: ShareRole
  /** Agency of the unit's latest owner use with one, preset for new owner uses (change owner-use-request). */
  managingAgency?: AgencyRef | null
}

export interface StatementLine {
  booking: Booking
  gross: string
  commission: string
  cleaning: string
  net: string
}

/** A row of the provider's document that is on no booking yet; only editors get them. */
export interface StatementOpenLine {
  id: number
  guestName: string
  arrival: string
  departure: string
  gross: string
  commission: string
  note: string | null
}

export interface Statement {
  id: number
  unit: UnitRef
  provider: string
  periodFrom: string
  periodTo: string
  statementDate: string
  payout: string
  lineCount: number
  canEdit: boolean
  version: number
  lines: StatementLine[]
  invoiceNumber: string | null
  /** The payout the provider's document states. */
  statedPayout: string | null
  /** Stated payout minus payout, null without a stated payout. */
  payoutDifference: string | null
  openLineCount: number
  openLines: StatementOpenLine[]
  toReview: boolean
}

export interface CalendarBooking {
  id: number
  arrival: string
  departure: string
  status: BookingStatus
  guestName: string | null
  externalRef: string | null
  reviewState: ReviewState
  kind: BookingKind
  /** A mail reports that this booking was cancelled; the cancellation is not applied yet. */
  cancellationReported: boolean
  /** Labels of an owner use. */
  labels: string[]
}

export interface CalendarUnit {
  id: number
  name: string
  archived: boolean
  canEdit: boolean
  bookings: CalendarBooking[]
}

/** One year with December of the previous year (`from`) and January of the next year (`to`). */
export interface Calendar {
  propertyId: number
  propertyName: string
  year: number
  from: string
  to: string
  units: CalendarUnit[]
}

export interface MonthFigures {
  month: number
  /** Guest stays only; owner uses are counted in `ownerNights`. */
  nights: number
  occupancy: number
  ownerNights: number
  settledNet: string
  plannedRent: string
}

export interface Overview {
  unitId: number
  year: number
  months: MonthFigures[]
  total: MonthFigures
  /** Owner-use nights per label, most first; `label` null for owner uses without a label. */
  ownerLabels: { label: string | null; nights: number }[]
}

/** Year totals of one unit in the comparison „Alle Einheiten“. */
export interface UnitTotal {
  unitId: number
  unitName: string
  propertyId: number
  propertyName: string
  propertyMultiUnit: boolean
  archived: boolean
  total: MonthFigures
}

export interface BookingFilter {
  propertyId?: number
  unitId?: number
  status?: BookingStatus
  from?: string
  to?: string
  q?: string
  /** Only bookings and changes awaiting review. */
  review?: boolean
  agencyId?: number
  kind?: BookingKind
  sort?: string
  page?: number
  size?: number
}

/** Marker of a booking whose cancellation a mail reports (spec bookings, „Cancellation reported by mail“). */
export const CANCELLATION_REPORTED = 'Stornierung gemeldet'

export function cancellationReported(b: Pick<Booking, 'proposal'>) {
  return b.proposal?.type === 'CANCELLATION'
}

// --- Booking mails (labels for the core inbox) ----------------------------------------------------

// Kept equal to KIND_LABELS in the backend's BookingMailHandler (checked by MailLabelsTest).
export const mailKindLabel: Record<string, string> = {
  CONFIRMATION: 'Bestätigung',
  SHORT_NOTICE: 'Last-Minute',
  CHANGE: 'Änderung',
  CANCELLATION: 'Stornierung',
  BLOCK_NOTICE: 'Blockung',
  OWNER_BLOCK: 'Eigentümerblockung',
  TICKET_RECEIPT: 'Eingangsbestätigung',
  EXTENSION: 'Verlängerung',
  STATEMENT: 'Abrechnung',
  INVOICE: 'Rechnung',
}

// Kept equal to RESULT_LABELS in the backend's BookingMailHandler (checked by MailLabelsTest).
export const mailResultLabel: Record<string, string> = {
  BOOKING_CREATED: 'Buchung angelegt',
  OWNER_USE_CREATED: 'Eigenbelegung angelegt',
  CHANGE_PROPOSED: 'Änderung vorgeschlagen',
  ATTACHED: 'Angehängt',
  UNASSIGNED_UNIT: 'Einheit zuordnen',
  NOT_MATCHED: 'Nicht zugeordnet',
  PERIOD_TAKEN: 'Zeitraum belegt',
  DISCARDED: 'Verworfen',
  STATEMENT_CREATED: 'Abrechnung angelegt',
  INVOICE_CREATED: 'Rechnung erfasst',
}

/** Display name of a unit: the property alone for single-unit properties. */
export function unitLabel(unit: Pick<UnitRef, 'name' | 'propertyName' | 'propertyMultiUnit'>) {
  return unit.propertyMultiUnit ? `${unit.propertyName} · ${unit.name}` : unit.propertyName
}

/** Distinct properties of the rental units, sorted by name. */
export function rentalProperties(units: RentalUnit[]) {
  const map = new Map<number, string>()
  units.forEach((u) => map.set(u.propertyId, u.propertyName))
  return [...map.entries()].map(([id, name]) => ({ id, name })).sort((a, b) => a.name.localeCompare(b.name, 'de'))
}

export const rentalKeys = {
  all: ['vacationrental'] as const,
  units: ['vacationrental', 'units'] as const,
  bookings: (filter: BookingFilter) => ['vacationrental', 'bookings', filter] as const,
  booking: (id: number) => ['vacationrental', 'booking', id] as const,
  statements: (unitId?: number) => ['vacationrental', 'statements', unitId ?? null] as const,
  statement: (id: number) => ['vacationrental', 'statement', id] as const,
  providers: (unitId: number) => ['vacationrental', 'providers', unitId] as const,
  agencies: ['vacationrental', 'agencies'] as const,
  overview: (unitId: number, year: number) => ['vacationrental', 'overview', unitId, year] as const,
  unitsOverview: (year: number) => ['vacationrental', 'overview', 'units', year] as const,
}

function query(params: Record<string, string | number | boolean | undefined | null>) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '' && v !== false) search.set(k, String(v))
  })
  const text = search.toString()
  return text ? `?${text}` : ''
}

export function useRentalUnits() {
  return useQuery({ queryKey: rentalKeys.units, queryFn: () => api<RentalUnit[]>('/api/vacationrental/units') })
}

/** Labels already used by owner uses of the unit. */
export function useOwnerLabels(unitId: number | null) {
  return useQuery({
    queryKey: ['vacationrental', 'owner-labels', unitId],
    queryFn: () => api<string[]>(`/api/vacationrental/units/${unitId}/owner-labels`),
    enabled: unitId !== null,
  })
}

/** „Eigenbelegung“ with its labels, e.g. „Eigenbelegung · Familie A, Freunde B“. */
export function ownerUseTitle(labels: string[]) {
  return labels.length ? `Eigenbelegung · ${labels.join(', ')}` : 'Eigenbelegung'
}

export function useAgencies() {
  return useQuery({ queryKey: rentalKeys.agencies, queryFn: () => api<Agency[]>('/api/vacationrental/agencies') })
}

export function useBookings(filter: BookingFilter) {
  return useQuery({
    queryKey: rentalKeys.bookings(filter),
    queryFn: () => api<BookingPage>(`/api/vacationrental/bookings${query({ ...filter })}`),
  })
}

export function useBooking(id: number | null) {
  return useQuery({
    queryKey: rentalKeys.booking(id ?? 0),
    queryFn: () => api<Booking>(`/api/vacationrental/bookings/${id}`),
    enabled: id !== null,
  })
}

/** The text of a booking's source; it never changes once stored. */
export function useBookingSource(bookingId: number, sourceId: number | null) {
  return useQuery({
    queryKey: ['vacationrental', 'booking', bookingId, 'source', sourceId ?? 0] as const,
    queryFn: () => api<SourceText>(`/api/vacationrental/bookings/${bookingId}/sources/${sourceId}`),
    enabled: sourceId !== null,
    staleTime: Infinity,
  })
}

export function useStatements(unitId?: number) {
  return useQuery({
    queryKey: rentalKeys.statements(unitId),
    queryFn: () => api<Statement[]>(`/api/vacationrental/statements${query({ unitId })}`),
  })
}

export function useStatement(id: number | null) {
  return useQuery({
    queryKey: rentalKeys.statement(id ?? 0),
    queryFn: () => api<Statement>(`/api/vacationrental/statements/${id}`),
    enabled: id !== null,
  })
}

export function useProviders(unitId: number | null) {
  return useQuery({
    queryKey: rentalKeys.providers(unitId ?? 0),
    queryFn: () => api<string[]>(`/api/vacationrental/statements/providers?unitId=${unitId}`),
    enabled: unitId !== null,
  })
}

/** Consecutive months of the calendar from a start month, loaded one by one in both directions. */
export function useCalendarYear(propertyId: number | null, year: number) {
  return useQuery({
    queryKey: ['vacationrental', 'calendar', propertyId ?? 0, year] as const,
    queryFn: () => api<Calendar>(`/api/vacationrental/occupancy/calendar?propertyId=${propertyId}&year=${year}`),
    enabled: propertyId !== null,
  })
}

export function useOverview(unitId: number | null, year: number) {
  return useQuery({
    queryKey: rentalKeys.overview(unitId ?? 0, year),
    queryFn: () => api<Overview>(`/api/vacationrental/occupancy/overview?unitId=${unitId}&year=${year}`),
    enabled: unitId !== null,
  })
}

/** Year totals of all visible vacation rental units, for „Alle Einheiten“. */
export function useUnitsOverview(year: number, enabled: boolean) {
  return useQuery({
    queryKey: rentalKeys.unitsOverview(year),
    queryFn: () => api<UnitTotal[]>(`/api/vacationrental/occupancy/overview/units?year=${year}`),
    enabled,
  })
}

/** Bookings, calendar, statements and figures depend on each other: refresh the whole module. */
export function useInvalidateRental() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: rentalKeys.all })
}

export interface CalendarLink {
  id: number
  unitId: number
  name: string
  withGuests: boolean
  createdAt: string
}

export function useCalendarLinks(unitId: number | null) {
  return useQuery({
    queryKey: ['vacationrental', 'calendar-links', unitId ?? 0] as const,
    queryFn: () => api<CalendarLink[]>(`/api/vacationrental/calendar-links?unitId=${unitId}`),
    enabled: unitId !== null,
  })
}
