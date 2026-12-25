import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { categories } from '@/core/ledger/fixtures'
import { booking, waldeck } from './fixtures'
import type { Invoice } from './invoices'

const URL = '/api/vacationrental/invoices'

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/categories': { body: categories },
  'GET /api/vacationrental/units': { body: [waldeck] },
}

/** An invented October invoice: two fixed positions and two stays, one of them with a booking. */
function invoice(overrides: Partial<Invoice> = {}): Invoice {
  return {
    id: 300,
    provider: 'Hausservice Beispiel',
    number: '4711',
    date: '2026-10-30',
    net: '218.50',
    vatRate: '19.00',
    vat: '41.52',
    gross: '260.02',
    sumDiffers: false,
    state: 'OPEN',
    version: 1,
    unit: { id: 70, name: 'Haus Waldeck', propertyName: 'Haus Waldeck', propertyMultiUnit: false },
    positions: [
      { line: 1, position: 1, quantity: '1.00', description: 'Hausbetreuung und Garten', net: '90.00', stayFrom: null, stayTo: null, categoryId: 7, suggestedCategoryId: null },
      { line: 2, position: 2, quantity: '1.50', description: 'Hecke geschnitten', net: '15.60', stayFrom: null, stayTo: null, categoryId: null, suggestedCategoryId: null },
      { line: 3, position: 3, quantity: '1.00', description: 'Endreinigung, Mieter Fam. Musterfrau v. 05.10.26 - 08.10.2026', net: '56.45', stayFrom: '2026-10-05', stayTo: '2026-10-08', categoryId: null, suggestedCategoryId: null },
      { line: 4, position: 4, quantity: '1.00', description: 'Endreinigung, Mieter Fam. Beispiel v. 27.10.26 - 03.11.2026', net: '56.45', stayFrom: '2026-10-27', stayTo: '2026-11-03', categoryId: null, suggestedCategoryId: null },
    ],
    stays: [
      { from: '2026-10-05', to: '2026-10-08', bookingId: 500, guest: 'Erika Musterfrau', net: '56.45', lines: [3] },
      { from: '2026-10-27', to: '2026-11-03', bookingId: null, guest: null, net: '56.45', lines: [4] },
    ],
    notes: ['27.10.2026 – 03.11.2026: kein Aufenthalt in Logis', '20.10.2026 – 22.10.2026: ohne Reinigung in dieser Rechnung'],
    costs: [],
    documentId: 77,
    ...overrides,
  }
}

describe('Service invoices', () => {
  it('lists invoices with their state', async () => {
    mockApi({
      ...base,
      [`GET ${URL}`]: {
        body: [
          { id: 300, provider: 'Hausservice Beispiel', number: '4711', date: '2026-10-30', gross: '260.02', state: 'OPEN', sumDiffers: true, unit: null },
        ],
      },
    })
    renderApp('/ferienvermietung/rechnungen')
    const row = await screen.findByRole('row', { name: /Hausservice Beispiel · Nr. 4711/ })
    expect(row).toHaveTextContent('zu prüfen')
    expect(row).toHaveTextContent('Summe weicht ab')
    expect(row).toHaveTextContent('260,02 €')
  })

  it('shows stays with bookings, the matching notes, and confirms with categories', async () => {
    let sent: unknown
    let current = invoice()
    mockApi({
      ...base,
      [`GET ${URL}/300`]: () => ({ body: current }),
      [`POST ${URL}/300/confirm`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        current = invoice({ state: 'CONFIRMED', version: 2, costs: [{ costId: 1, bookingId: 500, amount: '67.18' }] })
        return { body: current }
      },
    })
    renderApp('/ferienvermietung/rechnungen/300')
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Hausservice Beispiel · Rechnung 4711' })).toBeInTheDocument()
    const notes = screen.getByRole('status', { name: 'Abgleich mit Buchungen' })
    expect(notes).toHaveTextContent('27.10.2026 – 03.11.2026: kein Aufenthalt in Logis')
    expect(notes).toHaveTextContent('20.10.2026 – 22.10.2026: ohne Reinigung in dieser Rechnung')
    const stays = screen.getByRole('table', { name: 'Aufenthalte' })
    expect(within(stays).getByRole('link', { name: 'Erika Musterfrau' })).toHaveAttribute('href', '/ferienvermietung/buchungen/500')
    expect(within(stays).getByRole('row', { name: /27.10.2026/ })).toHaveTextContent('kein Aufenthalt in Logis')

    // Position 2 has no category yet.
    const confirm = screen.getByRole('button', { name: 'Bestätigen' })
    expect(confirm).toBeDisabled()
    const others = screen.getByRole('table', { name: 'Weitere Positionen' })
    await user.click(within(within(others).getByRole('row', { name: /Hecke geschnitten/ })).getByRole('combobox'))
    await user.click(await screen.findByRole('option', { name: 'Grundsteuer' }))
    await user.click(confirm)
    await waitFor(() => expect(sent).toEqual({ version: 1, categories: { 1: 7, 2: 6 } }))
    expect(await screen.findByRole('button', { name: 'Wieder öffnen' })).toBeInTheDocument()
    expect(screen.getByText(/1 Kosten der Einheit angelegt/)).toBeInTheDocument()
  })

  it('fills in suggested categories, marks them and names what is missing', async () => {
    let sent: unknown
    const [first, second, ...stays] = invoice().positions
    mockApi({
      ...base,
      [`GET ${URL}/300`]: {
        body: invoice({
          positions: [{ ...first, categoryId: null, suggestedCategoryId: 7 }, { ...second, suggestedCategoryId: 7 }, { ...second, line: 5, position: 5, description: 'Sonderposten' }, ...stays],
        }),
      },
      [`POST ${URL}/300/confirm`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { body: invoice({ state: 'CONFIRMED', version: 2 }) }
      },
    })
    renderApp('/ferienvermietung/rechnungen/300')
    const user = userEvent.setup()
    const others = await screen.findByRole('table', { name: 'Weitere Positionen' })
    const row = (name: RegExp) => within(others).getByRole('row', { name })
    expect(row(/Hausbetreuung/)).toHaveTextContent('Vorschlag')
    expect(row(/Hecke/)).toHaveTextContent('Vorschlag')
    expect(row(/Sonderposten/)).not.toHaveTextContent('Vorschlag')
    expect(screen.getByText(/Noch 1 Position ohne Kategorie/)).toBeInTheDocument()
    const confirm = screen.getByRole('button', { name: 'Bestätigen' })
    expect(confirm).toBeDisabled()

    // Choosing another category removes the mark.
    for (const name of [/Hecke/, /Sonderposten/]) {
      await user.click(within(row(name)).getByRole('combobox'))
      await user.click(await screen.findByRole('option', { name: 'Grundsteuer' }))
    }
    expect(row(/Hecke/)).not.toHaveTextContent('Vorschlag')
    expect(screen.queryByText(/ohne Kategorie/)).not.toBeInTheDocument()
    await user.click(confirm)
    await waitFor(() => expect(sent).toEqual({ version: 1, categories: { 1: 7, 2: 6, 5: 6 } }))
  })

  it('asks for the unit of a first invoice', async () => {
    let sent: unknown
    mockApi({
      ...base,
      [`GET ${URL}/300`]: { body: invoice({ unit: null, notes: [], stays: invoice().stays.map((s) => ({ ...s, bookingId: null, guest: null })) }) },
      [`PUT ${URL}/300/unit`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { body: invoice({ version: 2 }) }
      },
    })
    renderApp('/ferienvermietung/rechnungen/300')
    const user = userEvent.setup()
    expect(await screen.findByRole('button', { name: 'Bestätigen' })).toBeDisabled()
    await user.click(screen.getByRole('combobox', { name: 'Einheit' }))
    await user.click(await screen.findByRole('option', { name: 'Haus Waldeck' }))
    await waitFor(() => expect(sent).toEqual({ version: 1, unitId: 70 }))
  })

  it('reopens a confirmed invoice after asking', async () => {
    let reopened = false
    let current = invoice({ state: 'CONFIRMED' })
    mockApi({
      ...base,
      [`GET ${URL}/300`]: () => ({ body: current }),
      [`POST ${URL}/300/reopen`]: () => {
        reopened = true
        current = invoice({ version: 2 })
        return { body: current }
      },
    })
    renderApp('/ferienvermietung/rechnungen/300')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Wieder öffnen' }))
    await user.click(screen.getByRole('button', { name: 'Ja' }))
    await waitFor(() => expect(reopened).toBe(true))
    expect(await screen.findByRole('button', { name: 'Bestätigen' })).toBeInTheDocument()
  })

  it('shows the costs of a booking', async () => {
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings/500': { body: booking({ id: 500 }) },
      'GET /api/vacationrental/bookings/500/invoice-costs': {
        body: { total: '67.18', items: [{ invoiceId: 300, invoiceNumber: '4711', provider: 'Hausservice Beispiel', invoiceDate: '2026-10-30', amount: '67.18' }] },
      },
    })
    renderApp('/ferienvermietung/buchungen/500')
    const costs = await screen.findByRole('region', { name: 'Kosten' })
    expect(within(costs).getByRole('link', { name: /Hausservice Beispiel · Rechnung 4711/ })).toHaveAttribute('href', '/ferienvermietung/rechnungen/300')
    expect(costs).toHaveTextContent('Summe67,18 €')
  })
})
