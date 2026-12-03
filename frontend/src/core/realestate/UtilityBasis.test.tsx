import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp } from '@/test/renderApp'
import { account, categories, page } from '@/core/ledger/fixtures'
import type { Property } from './api'

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': { body: [] },
  'GET /api/categories': { body: categories },
  'GET /api/accounts': { body: [account()] },
  'GET /api/transactions': { body: page([]) },
}

const finances = {
  year: 2027,
  months: Array.from({ length: 12 }, (_, i) => ({ month: i + 1, income: '0.00', expenses: '0.00', result: '0.00' })),
  total: { month: 0, income: '0.00', expenses: '1000.00', result: '-1000.00' },
  items: [
    { date: '2027-03-01', unitId: null, unitName: null, kind: 'EXPENSE', label: 'Grundsteuer', amount: '1000.00', sourceType: 'realestate.cost', sourceId: 5, categoryName: 'Grundsteuer', counterparty: null, editable: true, allocation: 'AREA' },
  ],
  canRecord: true,
}

function property(overrides: Partial<Property> = {}): Property {
  return {
    id: 8,
    name: 'Haus Talblick',
    street: null,
    postalCode: null,
    city: 'Talstadt',
    legalEntity: { id: 10, name: 'Beispiel GbR', kind: 'PRIVATE_PERSON' },
    multiUnit: true,
    archived: false,
    myRole: 'OWNER',
    units: [
      { id: 81, name: 'Whg. 1', usage: 'LONG_TERM_RENTAL', archived: false, myRole: 'OWNER', livingArea: '62.50' },
      { id: 82, name: 'Whg. 2', usage: 'LONG_TERM_RENTAL', archived: false, myRole: 'OWNER', livingArea: null },
    ],
    ...overrides,
  }
}

describe('Living area', () => {
  it('shows the area of each unit and sends it with every change of a unit', async () => {
    let sent: unknown
    mockApi({
      ...base,
      'GET /api/properties/8': { body: property() },
      'GET /api/properties/8/finances': { body: finances },
      'PUT /api/units/82': (init) => ((sent = JSON.parse(String(init?.body))), { body: property() }),
    })
    renderApp('/immobilien/8')
    const user = userEvent.setup()
    const units = await screen.findByRole('region', { name: 'Einheiten' })
    expect(units).toHaveTextContent('Dauermiete · 62,5 m²')
    await user.click(within(units).getByRole('button', { name: 'Whg. 2 bearbeiten' }))
    const dialog = await screen.findByRole('dialog', { name: 'Einheit bearbeiten' })
    await user.type(within(dialog).getByLabelText('Wohnfläche (m²)'), '40')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toEqual({ name: 'Whg. 2', usage: 'LONG_TERM_RENTAL', livingArea: '40.00' }))
  })

  it('offers the area of a single-unit property on the property page', async () => {
    mockApi({
      ...base,
      'GET /api/properties/8': { body: property({ multiUnit: false, units: [{ id: 81, name: 'Haus Talblick', usage: 'LONG_TERM_RENTAL', archived: false, myRole: 'OWNER', livingArea: null }] }) },
      'GET /api/properties/8/finances': { body: finances },
    })
    renderApp('/immobilien/8')
    const user = userEvent.setup()
    const area = await screen.findByLabelText('Wohnfläche')
    expect(area).toHaveTextContent('Wohnfläche nicht erfasst')
    await user.click(within(area).getByRole('button', { name: 'Wohnfläche bearbeiten' }))
    expect(await screen.findByRole('dialog', { name: 'Einheit bearbeiten' })).toBeInTheDocument()
  })
})

describe('Allocation of costs', () => {
  it('shows the allocation in the list', async () => {
    mockApi({ ...base, 'GET /api/properties/8': { body: property() }, 'GET /api/properties/8/finances': { body: finances } })
    renderApp('/immobilien/8')
    expect(await screen.findByRole('row', { name: /Grundsteuer/ })).toHaveTextContent('nach Wohnfläche')
  })

  it('suggests the key of the category, offers keys by target and sends the allocation', async () => {
    let sent: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/properties/8': { body: property() },
      'GET /api/properties/8/finances': { body: finances },
      'GET /api/properties/8/costs/allocation-suggestion?categoryId=6&onUnit=false': { body: { allocation: 'AREA' } },
      'GET /api/properties/8/costs/allocation-suggestion?categoryId=6&onUnit=true': { body: { allocation: 'NONE' } },
      'POST /api/properties/8/costs': (init) => {
        sent = JSON.parse(String(init?.body))
        return { status: 201, body: { id: 9, propertyId: 8, unitId: null, date: '2027-03-01', amount: '1000.00', categoryId: 6, counterparty: null, note: null, allocation: 'AREA', version: 0 } }
      },
    })
    renderApp('/immobilien/8')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Kosten' }))
    const dialog = await screen.findByRole('dialog')
    const allocation = within(dialog).getByRole('combobox', { name: 'Umlage' })
    expect(allocation).toHaveTextContent('nicht umlagefähig')
    await user.click(within(dialog).getByRole('combobox', { name: 'Kategorie' }))
    await user.click(await screen.findByRole('option', { name: /Grundsteuer/ }))
    await waitFor(() => expect(allocation).toHaveTextContent('nach Wohnfläche'))

    // On a unit only „umlagefähig“ or not; the key does not fit there and is reset.
    await user.click(within(dialog).getByRole('combobox', { name: 'Einheit' }))
    await user.click(await screen.findByRole('option', { name: 'Whg. 2' }))
    expect(allocation).toHaveTextContent('nicht umlagefähig')
    await user.click(allocation)
    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['nicht umlagefähig', 'umlagefähig'])
    await user.keyboard('{Escape}')

    await user.click(within(dialog).getByRole('combobox', { name: 'Einheit' }))
    await user.click(await screen.findByRole('option', { name: 'Ganzes Objekt' }))
    await user.click(allocation)
    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['nicht umlagefähig', 'nach Wohnfläche', 'nach Personen', 'je Einheit gleich', 'nach Verbrauch'])
    await user.click(screen.getByRole('option', { name: 'nach Wohnfläche' }))
    await user.type(within(dialog).getByLabelText('Betrag (€)'), '1000')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toMatchObject({ unitId: null, categoryId: 6, allocation: 'AREA' }))
  })

  it('records a cost by consumption with meter kind and base share', async () => {
    let sent: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/properties/8': { body: property() },
      'GET /api/properties/8/finances': { body: finances },
      'POST /api/properties/8/costs': (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { status: 201, body: { id: 6 } }
      },
    })
    renderApp('/immobilien/8')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Kosten' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText('Betrag (€)'), '1000')
    await user.click(within(dialog).getByRole('combobox', { name: 'Umlage' }))
    await user.click(await screen.findByRole('option', { name: 'nach Verbrauch' }))
    await user.click(within(dialog).getByRole('combobox', { name: 'Zähler' }))
    await user.click(await screen.findByRole('option', { name: 'Heizung' }))
    expect(within(dialog).getByLabelText('Grundanteil (%)')).toHaveValue(30)
    await user.clear(within(dialog).getByLabelText('Grundanteil (%)'))
    await user.type(within(dialog).getByLabelText('Grundanteil (%)'), '40')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toMatchObject({ allocation: 'CONSUMPTION', meterKind: 'HEAT', baseShare: 40, unitId: null }))
  }, 20_000)
})
