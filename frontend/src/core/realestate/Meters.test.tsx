import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp } from '@/test/renderApp'
import { categories, account } from '@/core/ledger/fixtures'
import type { Property } from './api'
import type { Meter } from './meters'
import { formatReading, parseReading } from './meters'

const house: Property = {
  id: 8,
  name: 'Haus Talblick',
  street: null,
  postalCode: null,
  city: 'Talstadt',
  legalEntity: { id: 10, name: 'Beispiel GbR', kind: 'PARTNERSHIP' as Property['legalEntity']['kind'] },
  multiUnit: true,
  archived: false,
  myRole: 'OWNER',
  units: [
    { id: 81, name: 'Whg. 1', usage: 'LONG_TERM_RENTAL', archived: false, myRole: 'OWNER', livingArea: null },
    { id: 82, name: 'Whg. 2', usage: 'LONG_TERM_RENTAL', archived: false, myRole: 'OWNER', livingArea: null },
  ],
}

const water: Meter = {
  id: 5,
  unitId: 81,
  kind: 'HOT_WATER',
  number: 'WW-1001',
  measure: 'CUBIC_METRES',
  note: null,
  archived: false,
  canEdit: true,
  version: 0,
  readings: [
    { id: 52, date: '2027-12-31', value: '48.250', consumption: '35.750' },
    { id: 51, date: '2027-01-01', value: '12.500', consumption: null },
  ],
}

function setup(property: Property, meters: Meter[], extra: Record<string, unknown> = {}) {
  mockApi({
    'GET /api/auth/me': authenticated(),
    'GET /api/modules': { body: [] },
    'GET /api/categories': { body: categories },
    'GET /api/accounts': { body: [account()] },
    'GET /api/transactions': { body: { items: [], page: 0, size: 50, totalItems: 0 } },
    'GET /api/documents': { body: [] },
    [`GET /api/properties/${property.id}`]: { body: property },
    [`GET /api/properties/${property.id}/meters`]: { body: meters },
    ...(extra as Parameters<typeof mockApi>[0]),
  })
  renderApp(`/immobilien/${property.id}`)
}

describe('Meters', () => {
  it('parses and formats readings', () => {
    expect(parseReading('48,25')).toBe('48.25')
    expect(parseReading('1.234,567')).toBe('1234.567')
    expect(parseReading('12,3456')).toBeNull()
    expect(formatReading('48.250', 'CUBIC_METRES')).toBe('48,25 m³')
  })

  it('shows the last reading with the consumption and the history', async () => {
    setup(house, [water])
    const section = await screen.findByRole('region', { name: 'Zähler' })
    const list = await within(section).findByRole('list', { name: 'Zähler Whg. 1' })
    expect(list).toHaveTextContent('Warmwasser · WW-1001')
    expect(list).toHaveTextContent('48,25 m³ am 31.12.2027 · Verbrauch 35,75 m³')
    const user = userEvent.setup()
    await user.click(within(list).getByRole('button', { name: 'Verlauf zeigen: WW-1001' }))
    const history = within(list).getByRole('list', { name: 'Ablesungen WW-1001' })
    expect(history).toHaveTextContent('01.01.2027')
    expect(history).toHaveTextContent('12,5 m³')
  })

  it('adds a meter and records a reading', async () => {
    const sent: unknown[] = []
    setup(house, [water], {
      'POST /api/properties/8/meters': (init?: RequestInit) => {
        sent.push(JSON.parse(String(init?.body)))
        return { status: 201, body: water }
      },
      'POST /api/meters/5/readings': (init?: RequestInit) => {
        sent.push(JSON.parse(String(init?.body)))
        return { status: 201, body: { id: 53, date: '2028-01-31', value: '50.000' } }
      },
    })
    const user = userEvent.setup()
    const section = await screen.findByRole('region', { name: 'Zähler' })
    await user.click(within(section).getByRole('button', { name: 'Zähler' }))
    const dialog = await screen.findByRole('dialog', { name: 'Zähler anlegen' })
    await user.click(within(dialog).getByRole('combobox', { name: 'Art' }))
    await user.click(await screen.findByRole('option', { name: 'Heizung' }))
    expect(within(dialog).getByRole('combobox', { name: 'Einheit' })).toHaveTextContent('Einheiten')
    await user.type(within(dialog).getByLabelText('Zählernummer'), 'H-2')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent[0]).toEqual({ unitId: 81, kind: 'HEAT', measure: 'UNITS', number: 'H-2', note: '' }))

    await user.click(await within(section).findByRole('button', { name: 'Ablesung erfassen' }))
    const reading = await screen.findByRole('dialog', { name: 'Ablesung erfassen' })
    await user.type(within(reading).getByLabelText(/Zählerstand/), '50')
    await user.click(within(reading).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent[1]).toMatchObject({ value: '50' }))
  })

  it('shows a viewer of one flat its meters without actions', async () => {
    setup({ ...house, myRole: null, units: [{ ...house.units[1], myRole: 'VIEWER' }] }, [{ ...water, unitId: 82, canEdit: false }])
    const section = await screen.findByRole('region', { name: 'Zähler' })
    expect(await within(section).findByText(/WW-1001/)).toBeInTheDocument()
    expect(within(section).queryByRole('button', { name: 'Ablesung erfassen' })).not.toBeInTheDocument()
    expect(within(section).queryByRole('button', { name: 'Zähler' })).not.toBeInTheDocument()
  })
})
