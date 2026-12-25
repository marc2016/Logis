import { useQuery } from '@tanstack/react-query'
import { api } from '@/lib/api'

/** Service invoices of the holiday home's providers (spec service-invoices). */
export type InvoiceState = 'OPEN' | 'CONFIRMED' | 'DISCARDED'

export const invoiceStateLabel: Record<InvoiceState, string> = {
  OPEN: 'zu prüfen',
  CONFIRMED: 'bestätigt',
  DISCARDED: 'verworfen',
}

export const invoiceStateVariant = { OPEN: 'default', CONFIRMED: 'success', DISCARDED: 'secondary' } as const satisfies Record<InvoiceState, string>

export interface InvoiceUnit {
  id: number
  name: string
  propertyName: string
  propertyMultiUnit: boolean
}

export interface InvoiceSummary {
  id: number
  provider: string
  number: string
  date: string
  gross: string
  state: InvoiceState
  sumDiffers: boolean
  unit: InvoiceUnit | null
}

export interface InvoicePosition {
  line: number
  position: number
  quantity: string
  description: string
  net: string
  stayFrom: string | null
  stayTo: string | null
  categoryId: number | null
  /** Only for positions of an open invoice without category. */
  suggestedCategoryId: number | null
}

export interface InvoiceStay {
  from: string
  to: string
  bookingId: number | null
  guest: string | null
  net: string
  lines: number[]
}

export interface InvoiceCost {
  costId: number
  bookingId: number | null
  amount: string
}

export interface Invoice {
  id: number
  provider: string
  number: string
  date: string
  net: string
  vatRate: string
  vat: string | null
  gross: string
  sumDiffers: boolean
  state: InvoiceState
  version: number
  unit: InvoiceUnit | null
  positions: InvoicePosition[]
  stays: InvoiceStay[]
  notes: string[]
  costs: InvoiceCost[]
  documentId: number | null
}

export interface BookingInvoiceCosts {
  total: string
  items: { invoiceId: number; invoiceNumber: string; provider: string; invoiceDate: string; amount: string }[]
}

export const INVOICES = '/api/vacationrental/invoices'
export const INVOICE_LINK = 'vacationrental.invoice'

export function invoicePath(id: number) {
  return `/ferienvermietung/rechnungen/${id}`
}

export function useInvoices() {
  return useQuery({ queryKey: ['vacationrental', 'invoices'], queryFn: () => api<InvoiceSummary[]>(INVOICES) })
}

export function useInvoice(id: number | null) {
  return useQuery({
    queryKey: ['vacationrental', 'invoice', id],
    queryFn: () => api<Invoice>(`${INVOICES}/${id}`),
    enabled: id !== null,
  })
}

export function useBookingInvoiceCosts(bookingId: number) {
  return useQuery({
    queryKey: ['vacationrental', 'booking-invoice-costs', bookingId],
    queryFn: () => api<BookingInvoiceCosts>(`/api/vacationrental/bookings/${bookingId}/invoice-costs`),
  })
}
