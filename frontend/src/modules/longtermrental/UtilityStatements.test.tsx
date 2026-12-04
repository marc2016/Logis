import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, longTermRentalActive, mockApi, renderApp } from '@/test/renderApp'
import type { UtilityResult, UtilityStatement } from './utility'

const URL = '/api/longtermrental/utility-statements'

function result(overrides: Partial<UtilityResult> = {}): UtilityResult {
  return {
    tenancyId: 600,
    unitId: 81,
    unitName: 'Whg. 1',
    tenants: ['Erika Musterfrau'],
    startDate: '2026-01-01',
    endDate: null,
    occupants: 2,
    days: 365,
    shares: { '1': '600.00', '2': '0.00' },
    share: '600.00',
    advances: '1800.00',
    result: '-1200.00',
    documentId: null,
    sentAt: null,
    sentTo: null,
    emails: ['erika@example.org'],
    withoutEmail: [],
    ...overrides,
  }
}

function statement(overrides: Partial<UtilityStatement> = {}): UtilityStatement {
  return {
    id: 900,
    propertyId: 7,
    propertyName: 'Haus Talblick',
    multiUnit: true,
    periodFrom: '2027-01-01',
    periodTo: '2027-12-31',
    periodLabel: '2027',
    state: 'DRAFT',
    settledOn: null,
    canEdit: true,
    costs: [
      { costId: 1, date: '2027-06-01', label: 'Grundsteuer', amount: '1000.00', allocation: 'AREA', unitId: null, unitName: null, ownerShare: '0.00', meterKind: null, baseShare: null },
      { costId: 2, date: '2027-03-01', label: 'Heizöl', amount: '720.00', allocation: 'DIRECT', unitId: 82, unitName: 'Whg. 2', ownerShare: '0.00', meterKind: null, baseShare: null },
    ],
    results: [
      result(),
      result({ tenancyId: 601, unitId: 82, unitName: 'Whg. 2', tenants: ['Max Mustermann'], occupants: 1, shares: { '1': '400.00', '2': '720.00' }, share: '1120.00', advances: '900.00', result: '220.00' }),
    ],
    missing: [],
    hints: [],
    ...overrides,
  }
}

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': longTermRentalActive,
}

describe('Utility statements', () => {
  it('lists statements and starts a draft for the previous year', async () => {
    let sent: unknown
    mockApi({
      ...base,
      [`GET ${URL}`]: { body: [{ id: 900, propertyId: 7, propertyName: 'Haus Talblick', periodFrom: '2026-01-01', periodTo: '2026-12-31', periodLabel: '2026', state: 'SETTLED', settledOn: '2027-03-10', canEdit: true }] },
      [`GET ${URL}/properties`]: { body: [{ id: 7, name: 'Haus Talblick' }] },
      [`POST ${URL}`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { status: 201, body: statement({ id: 901 }) }
      },
      [`GET ${URL}/901`]: { body: statement({ id: 901 }) },
    })
    renderApp('/dauervermietung/nebenkosten')
    const user = userEvent.setup()
    const row = await screen.findByRole('row', { name: /Nebenkostenabrechnung Haus Talblick 2026/ })
    expect(row).toHaveTextContent('abgerechnet am 10.03.2027')
    await user.click(screen.getByRole('button', { name: 'Abrechnung' }))
    const dialog = await screen.findByRole('dialog')
    const lastYear = new Date().getFullYear() - 1
    expect(within(dialog).getByLabelText('Von')).toHaveValue(`${lastYear}-01-01`)
    await user.click(within(dialog).getByRole('button', { name: 'Entwurf anlegen' }))
    await waitFor(() => expect(sent).toEqual({ propertyId: 7, periodFrom: `${lastYear}-01-01`, periodTo: `${lastYear}-12-31` }))
    expect(await screen.findByRole('heading', { name: 'Nebenkostenabrechnung 2027' })).toBeInTheDocument()
  })

  it('shows results, shares per cost and settles the draft', async () => {
    let settled = false
    mockApi({
      ...base,
      [`GET ${URL}/900`]: () => ({ body: settled ? statement({ state: 'SETTLED', settledOn: '2028-03-15', results: [result({ documentId: 77 })] }) : statement() }),
      [`POST ${URL}/900/settle`]: () => {
        settled = true
        return { body: statement({ state: 'SETTLED' }) }
      },
    })
    renderApp('/dauervermietung/nebenkosten/900')
    const user = userEvent.setup()
    const results = await screen.findByRole('table', { name: 'Ergebnisse' })
    expect(within(results).getByRole('row', { name: /Erika Musterfrau/ })).toHaveTextContent('Guthaben 1.200,00 €')
    expect(within(results).getByRole('row', { name: /Max Mustermann/ })).toHaveTextContent('Nachzahlung 220,00 €')
    const costs = screen.getByRole('table', { name: 'Kosten' })
    expect(within(costs).getByRole('row', { name: /Heizöl/ })).toHaveTextContent('umlagefähig · Whg. 2')
    expect(within(costs).getByRole('row', { name: /Grundsteuer/ })).toHaveTextContent('nach Wohnfläche')

    await user.click(screen.getByRole('button', { name: 'Abrechnen' }))
    await user.click(screen.getByRole('button', { name: 'Ja' }))
    await waitFor(() => expect(settled).toBe(true))
    expect(await screen.findByText('abgerechnet am 15.03.2028')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'PDF für Erika Musterfrau' })).toHaveAttribute('href', '/api/documents/77?inline=true')
    expect(screen.getByRole('link', { name: 'PDF für Erika Musterfrau' })).toHaveAttribute('target', '_blank')
    expect(screen.getByRole('button', { name: 'Stornieren' })).toBeInTheDocument()
  })

  it('names missing data and blocks settling', async () => {
    mockApi({ ...base, [`GET ${URL}/900`]: { body: statement({ missing: ['Whg. 2: Wohnfläche fehlt'] }) } })
    renderApp('/dauervermietung/nebenkosten/900')
    const missing = await screen.findByRole('status', { name: 'Fehlende Angaben' })
    expect(missing).toHaveTextContent('Whg. 2: Wohnfläche fehlt')
    expect(screen.getByRole('button', { name: 'Abrechnen' })).toBeDisabled()
  })

  it('shows a viewer of one unit only that tenancy and no actions', async () => {
    mockApi({
      ...base,
      [`GET ${URL}/900`]: { body: statement({ canEdit: false, results: [result({ tenancyId: 601, unitName: 'Whg. 2', tenants: ['Max Mustermann'] })] }) },
    })
    renderApp('/dauervermietung/nebenkosten/900')
    const results = await screen.findByRole('table', { name: 'Ergebnisse' })
    expect(within(results).getAllByRole('row')).toHaveLength(2)
    expect(within(results).queryByText('Erika Musterfrau')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Abrechnen' })).not.toBeInTheDocument()
  })

  it('sends a settled statement to all tenants and names those without an address', async () => {
    let sent: unknown
    const settled = statement({
      state: 'SETTLED',
      settledOn: '2028-03-15',
      results: [
        result({ documentId: 77 }),
        result({ tenancyId: 601, unitName: 'Whg. 2', tenants: ['Max Mustermann'], emails: [], withoutEmail: ['Max Mustermann'], documentId: 78 }),
      ],
    })
    mockApi({
      ...base,
      [`GET ${URL}/900`]: () => ({ body: settled }),
      [`POST ${URL}/900/send`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { body: { statement: settled, problems: ['Max Mustermann: keine E-Mail-Adresse'] } }
      },
    })
    renderApp('/dauervermietung/nebenkosten/900')
    const user = userEvent.setup()
    const results = await screen.findByRole('table', { name: 'Ergebnisse' })
    expect(within(results).getByRole('row', { name: /Erika Musterfrau/ })).toHaveTextContent('noch nicht gesendet · an erika@example.org')
    expect(within(results).getByRole('row', { name: /Max Mustermann/ })).toHaveTextContent('keine E-Mail-Adresse')
    expect(within(results).queryByRole('button', { name: /Max Mustermann/ })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Alle senden' }))
    expect(screen.getByText(/1 Mails mit PDF gehen raus/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Ja' }))
    await waitFor(() => expect(sent).toEqual({ tenancyIds: [] }))
    expect(await screen.findByRole('status', { name: 'Hinweise zum Versand' })).toHaveTextContent('Max Mustermann: keine E-Mail-Adresse')
  })

  it('sends one tenancy again and shows when it was sent', async () => {
    let sent: unknown
    const settled = statement({
      state: 'SETTLED',
      settledOn: '2028-03-15',
      results: [result({ documentId: 77, sentAt: '2028-03-16T09:00:00Z', sentTo: 'erika@example.org' })],
    })
    mockApi({
      ...base,
      [`GET ${URL}/900`]: { body: settled },
      [`POST ${URL}/900/send`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { body: { statement: settled, problems: [] } }
      },
    })
    renderApp('/dauervermietung/nebenkosten/900')
    const user = userEvent.setup()
    const row = within(await screen.findByRole('table', { name: 'Ergebnisse' })).getByRole('row', { name: /Erika Musterfrau/ })
    expect(row).toHaveTextContent('gesendet am 16.03.2028 an erika@example.org')
    await user.click(within(row).getByRole('button', { name: 'Erneut senden: Erika Musterfrau' }))
    await waitFor(() => expect(sent).toEqual({ tenancyIds: [600] }))
  })

  it('names the meter kind and base share of costs by consumption and shows hints', async () => {
    mockApi({
      ...base,
      [`GET ${URL}/900`]: {
        body: statement({
          costs: [
            { costId: 3, date: '2027-12-01', label: 'Warmwasser', amount: '1000.00', allocation: 'CONSUMPTION', unitId: null, unitName: null, ownerShare: '0.00', meterKind: 'HOT_WATER', baseShare: 30 },
          ],
          hints: ['Whg. 2: Verbrauch Warmwasser nach Tagen aufgeteilt'],
        }),
      },
    })
    renderApp('/dauervermietung/nebenkosten/900')
    const costs = await screen.findByRole('table', { name: 'Kosten' })
    expect(within(costs).getByRole('row', { name: /Warmwasser/ })).toHaveTextContent('nach Verbrauch Warmwasser (30 % nach Wohnfläche)')
    expect(screen.getByRole('note', { name: 'Hinweise' })).toHaveTextContent('Whg. 2: Verbrauch Warmwasser nach Tagen aufgeteilt')
    // Hints do not block settling.
    expect(screen.getByRole('button', { name: 'Abrechnen' })).toBeEnabled()
  })
})
