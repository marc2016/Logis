import { createElement } from 'react'
import { Navigate } from 'react-router'
import { DoorOpenIcon, FileSignatureIcon, KeyRoundIcon, ReceiptTextIcon } from 'lucide-react'
import type { LogisModule } from '@/app/types'
import { longTermRentalWidgets } from './dashboard/widgets'

export const longTermRentalModule: LogisModule = {
  id: 'longtermrental',
  label: 'Dauervermietung',
  icon: KeyRoundIcon,
  order: 200,
  basePath: 'dauervermietung',
  navItems: [
    { label: 'Mietverhältnisse', path: 'mietverhaeltnisse', icon: FileSignatureIcon },
    { label: 'Einheiten', path: 'einheiten', icon: DoorOpenIcon },
    { label: 'Nebenkostenabrechnungen', path: 'nebenkosten', icon: ReceiptTextIcon },
  ],
  // Pages load on first use, so the module does not grow the main bundle.
  routes: [
    { index: true, element: createElement(Navigate, { to: 'mietverhaeltnisse', replace: true }) },
    { path: 'mietverhaeltnisse', lazy: async () => ({ Component: (await import('./pages/MietverhaeltnissePage')).MietverhaeltnissePage }) },
    { path: 'mietverhaeltnisse/:tenancyId', lazy: async () => ({ Component: (await import('./pages/TenancyPage')).TenancyPage }) },
    { path: 'nebenkosten', lazy: async () => ({ Component: (await import('./pages/NebenkostenPage')).NebenkostenPage }) },
    { path: 'nebenkosten/:statementId', lazy: async () => ({ Component: (await import('./pages/UtilityStatementPage')).UtilityStatementPage }) },
    { path: 'einheiten', lazy: async () => ({ Component: (await import('./pages/EinheitenPage')).EinheitenPage }) },
  ],
  dashboardWidgets: longTermRentalWidgets,
}
