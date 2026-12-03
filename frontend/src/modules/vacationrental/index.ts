import { createElement } from 'react'
import { Navigate } from 'react-router'
import { BarChart3Icon, CalendarDaysIcon, FileTextIcon, HandshakeIcon, HouseIcon, ListIcon, ReceiptTextIcon, TagsIcon } from 'lucide-react'
import type { LogisModule } from '@/app/types'
import { mailKindLabel, mailResultLabel } from './api'
import { BookingMailActions } from './BookingMailActions'
import { BulkMailActions } from './BulkMailActions'
import { rentalTodoSources, rentalWidgets } from './dashboard/widgets'

export const vacationRentalModule: LogisModule = {
  id: 'vacationrental',
  label: 'Ferienvermietung',
  icon: HouseIcon,
  order: 100,
  basePath: 'ferienvermietung',
  navItems: [
    { label: 'Buchungen', path: 'buchungen', icon: ListIcon },
    { label: 'Kalender', path: 'kalender', icon: CalendarDaysIcon },
    { label: 'Abrechnungen', path: 'abrechnungen', icon: ReceiptTextIcon },
    { label: 'Rechnungen', path: 'rechnungen', icon: FileTextIcon },
    { label: 'Auswertung', path: 'auswertung', icon: BarChart3Icon },
    { label: 'Vermittler', path: 'vermittler', icon: HandshakeIcon },
    { label: 'Labels', path: 'labels', icon: TagsIcon },
  ],
  // Pages load on first use, so the module does not grow the main bundle.
  routes: [
    { index: true, element: createElement(Navigate, { to: 'buchungen', replace: true }) },
    { path: 'labels', lazy: async () => ({ Component: (await import('./pages/LabelsPage')).LabelsPage }) },
    { path: 'buchungen', lazy: async () => ({ Component: (await import('./pages/BuchungenPage')).BuchungenPage }) },
    { path: 'pruefen', lazy: async () => ({ Component: (await import('./pages/ReviewStartPage')).ReviewStartPage }) },
    { path: 'buchungen/:bookingId', lazy: async () => ({ Component: (await import('./pages/BookingPage')).BookingPage }) },
    { path: 'kalender', lazy: async () => ({ Component: (await import('./pages/KalenderPage')).KalenderPage }) },
    { path: 'abrechnungen', lazy: async () => ({ Component: (await import('./pages/AbrechnungenPage')).AbrechnungenPage }) },
    { path: 'abrechnungen/:statementId', lazy: async () => ({ Component: (await import('./pages/StatementPage')).StatementPage }) },
    { path: 'rechnungen', lazy: async () => ({ Component: (await import('./pages/RechnungenPage')).RechnungenPage }) },
    { path: 'rechnungen/:invoiceId', lazy: async () => ({ Component: (await import('./pages/InvoicePage')).InvoicePage }) },
    { path: 'auswertung', lazy: async () => ({ Component: (await import('./pages/AuswertungPage')).AuswertungPage }) },
    { path: 'vermittler', lazy: async () => ({ Component: (await import('./pages/VermittlerPage')).VermittlerPage }) },
  ],
  mailResultLabels: mailResultLabel,
  mailKindLabels: mailKindLabel,
  MailActions: BookingMailActions,
  BulkMailActions,
  dashboardWidgets: rentalWidgets,
  todoSources: rentalTodoSources,
}
