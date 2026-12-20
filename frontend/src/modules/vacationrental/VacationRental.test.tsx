import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { categories } from '@/core/ledger/fixtures'
import type { Overview } from './api'
import { booking, bookingPage, waldeck, statement } from './fixtures'

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/categories': { body: categories },
  'GET /api/vacationrental/units': { body: [waldeck] },
}

function pdf(name = 'Bestätigung.pdf') {
  return new File(['%PDF-1.7'], name, { type: 'application/pdf' })
}

describe('Bookings grid', () => {
  it('sends the sort when a column header is clicked', async () => {
    const fetch = mockApi({ ...base, 'GET /api/vacationrental/bookings': { body: bookingPage([booking()]) } })
    renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    expect(await screen.findByText('Max Gast')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Anreise/ }))
    await waitFor(() => expect(fetch.mock.calls.map((c) => String(c[0]))).toContainEqual(expect.stringContaining('sort=arrival%2Casc')))
  })

  it('takes filters and sorting from the URL', async () => {
    const fetch = mockApi({ ...base, 'GET /api/vacationrental/bookings': { body: bookingPage([]) } })
    renderApp('/ferienvermietung/buchungen?status=PLANNED&q=250905&sort=nights,asc')
    expect(await screen.findByText('Keine Buchungen gefunden.')).toBeInTheDocument()
    const url = fetch.mock.calls.map((c) => String(c[0])).find((u) => u.startsWith('/api/vacationrental/bookings'))!
    expect(url).toContain('status=PLANNED')
    expect(url).toContain('q=250905')
    expect(url).toContain('sort=nights%2Casc')
    expect(screen.getByRole('columnheader', { name: /Nächte/ })).toHaveAttribute('aria-sort', 'ascending')
  })

  it('filters by a period typed as TT.MM.JJJJ and keeps it in the address', async () => {
    const fetch = mockApi({ ...base, 'GET /api/vacationrental/bookings': { body: bookingPage([]) } })
    const { router } = renderApp('/ferienvermietung/buchungen?to=2026-12-31')
    const user = userEvent.setup()
    expect(await screen.findByText('Keine Buchungen gefunden.')).toBeInTheDocument()
    // A date from the address shows in German format.
    expect(screen.getByRole('textbox', { name: 'Bis' })).toHaveValue('31.12.2026')
    await user.type(screen.getByRole('textbox', { name: 'Von' }), '01.12.2026')
    await waitFor(() => expect(router.state.location.search).toContain('from=2026-12-01'))
    await waitFor(() =>
      expect(fetch.mock.calls.map((c) => String(c[0]))).toContainEqual(expect.stringMatching(/from=2026-12-01.*to=2026-12-31/)),
    )
    // Clearing the field removes it from the address.
    await user.clear(screen.getByRole('textbox', { name: 'Von' }))
    await waitFor(() => expect(router.state.location.search).not.toContain('from='))
  })

  it('opens the dialog with the button at the top right', async () => {
    mockApi({ ...base, 'GET /api/vacationrental/bookings': { body: bookingPage([]) } })
    renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Buchung' }))
    expect(await screen.findByRole('heading', { name: 'Buchung erfassen' })).toBeInTheDocument()
  })
})

describe('Owner use', () => {
  it('records an owner use without guests or rent', async () => {
    let created: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings': { body: bookingPage([]) },
      'POST /api/vacationrental/bookings': (init) => {
        created = JSON.parse(String(init?.body))
        return { status: 201, body: booking({ id: 504, kind: 'OWNER', guest: null, adults: 0, expectedRent: null }) }
      },
      'GET /api/vacationrental/bookings/504': { body: booking({ id: 504, kind: 'OWNER', guest: null, adults: 0, expectedRent: null }) },
      'GET /api/documents': { body: [] },
    })
    renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Buchung' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByRole('combobox', { name: 'Einheit' })).toHaveTextContent('Haus Waldeck'))
    expect(within(dialog).getByRole('radio', { name: 'Gastbuchung' })).toHaveAttribute('aria-checked', 'true')
    await user.click(within(dialog).getByRole('radio', { name: 'Eigenbelegung' }))
    expect(within(dialog).queryByLabelText('Erwachsene')).not.toBeInTheDocument()
    expect(within(dialog).queryByLabelText('Mietpreis (€)')).not.toBeInTheDocument()
    expect(within(dialog).queryByRole('region', { name: 'Gast' })).not.toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(created).toMatchObject({ kind: 'OWNER', expectedRent: null }))
  })

  it('shows an owner use on its page without guest and rent', async () => {
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings/504': { body: booking({ id: 504, kind: 'OWNER', guest: null, adults: 0, expectedRent: null }) },
      'GET /api/documents': { body: [] },
    })
    renderApp('/ferienvermietung/buchungen/504')
    expect(await screen.findByRole('heading', { name: 'Eigenbelegung', level: 1 })).toBeInTheDocument()
    expect(screen.queryByLabelText('Erwachsene')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Gastdaten löschen' })).not.toBeInTheDocument()
  })

  it('shows the kind in the list and filters by it', async () => {
    const fetch = mockApi({
      ...base,
      'GET /api/vacationrental/bookings': { body: bookingPage([booking({ kind: 'OWNER', guest: null })]) },
    })
    renderApp('/ferienvermietung/buchungen?kind=OWNER')
    expect(await screen.findByRole('cell', { name: 'Eigenbelegung' })).toBeInTheDocument()
    const url = fetch.mock.calls.map((c) => String(c[0])).find((u) => u.startsWith('/api/vacationrental/bookings'))!
    expect(url).toContain('kind=OWNER')
    expect(screen.getByRole('combobox', { name: 'Art' })).toHaveTextContent('Eigenbelegung')
  })
})

describe('Agencies on bookings', () => {
  const agency = { id: 3, name: 'Fewo & Meer', contactEmail: null, archived: false, version: 0, aliases: [{ id: 30, alias: 'Fewo & Meer' }], bookingCount: 1, editable: true }

  it('creates a new agency from the booking dialog and saves it on the booking', async () => {
    let createdAgency: Record<string, unknown> | undefined
    let created: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/vacationrental/agencies': { body: [agency] },
      'GET /api/vacationrental/bookings': { body: bookingPage([]) },
      'POST /api/vacationrental/agencies': (init) => {
        createdAgency = JSON.parse(String(init?.body))
        return { status: 201, body: { id: 4, name: 'Ferienbüro Nord', contactEmail: null, archived: false, version: 0, aliases: [], bookingCount: 0, editable: true } }
      },
      'POST /api/vacationrental/bookings': (init) => {
        created = JSON.parse(String(init?.body))
        return { status: 201, body: booking({ id: 503 }) }
      },
    })
    renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Buchung' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByRole('combobox', { name: 'Einheit' })).toHaveTextContent('Haus Waldeck'))
    expect(within(dialog).queryByText('Kanal')).not.toBeInTheDocument()
    await user.click(within(dialog).getByRole('combobox', { name: /Vermittler/ }))
    await user.type(await screen.findByPlaceholderText('Vermittler suchen oder anlegen'), 'Ferienbüro Nord')
    await user.click(await screen.findByRole('option', { name: /„Ferienbüro Nord“ anlegen/ }))
    await waitFor(() => expect(within(dialog).getByRole('combobox', { name: /Vermittler/ })).toHaveTextContent('Ferienbüro Nord'))
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))

    await waitFor(() => expect(created).toMatchObject({ agencyId: 4 }))
    expect(createdAgency).toEqual({ name: 'Ferienbüro Nord' })
    expect(created).not.toHaveProperty('channel')
  })

  it('shows the agency name in the list and filters by agency', async () => {
    const fetch = mockApi({
      ...base,
      'GET /api/vacationrental/agencies': { body: [agency] },
      'GET /api/vacationrental/bookings': { body: bookingPage([booking({ agency: { id: 3, name: 'Fewo & Meer', archived: false } })]) },
    })
    renderApp('/ferienvermietung/buchungen?agencyId=3')
    expect(await screen.findByRole('cell', { name: 'Fewo & Meer' })).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: /Kanal/ })).not.toBeInTheDocument()
    const url = fetch.mock.calls.map((c) => String(c[0])).find((u) => u.startsWith('/api/vacationrental/bookings'))!
    expect(url).toContain('agencyId=3')
    await waitFor(() => expect(screen.getByRole('combobox', { name: 'Vermittler' })).toHaveTextContent('Fewo & Meer'))
  })
})

describe('Booking dialog', () => {
  it('uploads files chosen on create after saving', async () => {
    const uploads: string[] = []
    let created: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings': { body: bookingPage([]) },
      'POST /api/vacationrental/bookings': (init) => {
        created = JSON.parse(String(init?.body))
        return { status: 201, body: booking({ id: 501 }) }
      },
      'POST /api/documents': (init) => {
        const body = init?.body as FormData
        uploads.push(`${body.get('ownerType')}:${body.get('ownerId')}:${(body.get('file') as File).name}`)
        return { status: 201, body: { id: 1, fileName: 'Bestätigung.pdf', contentType: 'application/pdf', sizeBytes: 8, createdAt: '' } }
      },
    })
    renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Buchung' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByRole('combobox', { name: 'Einheit' })).toHaveTextContent('Haus Waldeck'))
    await user.type(within(dialog).getByLabelText('Buchungsnummer'), '250905')
    await user.upload(within(dialog).getByLabelText('Dokument auswählen'), pdf())
    expect(within(dialog).getByText('Bestätigung.pdf')).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))

    await waitFor(() => expect(uploads).toEqual(['vacationrental.booking:501:Bestätigung.pdf']))
    expect(created).toMatchObject({ unitId: 70, externalRef: '250905' })
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('keeps the saved booking when an upload fails', async () => {
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings': { body: bookingPage([]) },
      'POST /api/vacationrental/bookings': { status: 201, body: booking({ id: 502 }) },
      'GET /api/vacationrental/bookings/502': { body: booking({ id: 502 }) },
      'POST /api/documents': { status: 400, body: { detail: 'Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB' } },
      'GET /api/documents': { body: [] },
    })
    const { router } = renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Buchung' }))
    const dialog = await screen.findByRole('dialog')
    await waitFor(() => expect(within(dialog).getByRole('combobox', { name: 'Einheit' })).toHaveTextContent('Haus Waldeck'))
    await user.upload(within(dialog).getByLabelText('Dokument auswählen'), pdf('kaputt.pdf'))
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))

    // The booking is saved: its page opens, where the document can be tried again.
    await waitFor(() => expect(router.state.location.pathname).toBe('/ferienvermietung/buchungen/502'))
    expect(await screen.findByText(/kaputt\.pdf: Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB/)).toBeInTheDocument()
    // The form is rebuilt when the saved booking loads, so look the field up again on each try.
    await waitFor(() => expect(screen.getByLabelText('Dokument auswählen')).toBeInTheDocument())
  })

  it('shows viewers neither contact data nor documents', async () => {
    const viewerBooking = booking({
      canEdit: false,
      guest: { name: 'Max Gast', street: null, postalCode: null, city: null, country: null, phone: null, email: null },
    })
    mockApi({
      ...base,
      'GET /api/vacationrental/units': { body: [{ ...waldeck, myRole: 'VIEWER' }] },
      'GET /api/vacationrental/bookings': { body: bookingPage([viewerBooking]) },
      'GET /api/vacationrental/bookings/500': { body: viewerBooking },
    })
    renderApp('/ferienvermietung/buchungen')
    const user = userEvent.setup()
    expect(await screen.findByRole('row', { name: /Buchung 250905/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Buchung' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('row', { name: /Buchung 250905/ }))
    expect(await screen.findByRole('heading', { name: 'Max Gast' })).toBeInTheDocument()
    expect(screen.getByLabelText('Name')).toHaveValue('Max Gast')
    expect(screen.queryByLabelText('E-Mail')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Telefon')).not.toBeInTheDocument()
    expect(screen.queryByText('Dokumente')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Speichern' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Quelle' })).not.toBeInTheDocument()
  })
})

describe('Statements', () => {
  it('does not save a statement with an invalid date', async () => {
    const fetch = mockApi({
      ...base,
      'GET /api/vacationrental/statements': { body: [] },
      'GET /api/vacationrental/statements/providers': { body: [] },
    })
    renderApp('/ferienvermietung/abrechnungen')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Abrechnung' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText('Dienstleister'), 'Fewo & Meer')
    // The dialog suggests dates; replace them.
    for (const [name, text] of [['Zeitraum von', '01.10.2026'], ['bis', '31.10.2026'], ['Abrechnungsdatum', '31.02.2026']]) {
      const field = within(dialog).getByRole('textbox', { name })
      await user.clear(field)
      await user.type(field, text)
    }
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    expect(await within(dialog).findAllByText('Bitte ein gültiges Datum eingeben.')).toHaveLength(1)
    expect(within(dialog).getByRole('textbox', { name: 'Abrechnungsdatum' })).toHaveAttribute('aria-invalid', 'true')
    expect(fetch.mock.calls.some(([, init]) => (init as RequestInit | undefined)?.method === 'POST')).toBe(false)
  })

  it('shows the net per line and the payout after assigning a booking', async () => {
    let assigned = false
    const settledLine = {
      booking: booking({ status: 'SETTLED', statementId: 900 }),
      gross: '248.58',
      commission: '37.29',
      cleaning: '60.00',
      net: '151.29',
    }
    mockApi({
      ...base,
      'GET /api/vacationrental/statements': { body: [statement()] },
      'GET /api/vacationrental/statements/900': () => ({
        body: assigned ? statement({ payout: '151.29', lineCount: 1, lines: [settledLine] }) : statement(),
      }),
      'GET /api/vacationrental/bookings': { body: bookingPage([booking()]) },
      'PUT /api/vacationrental/statements/900/lines/500': (init) => {
        assigned = true
        expect(JSON.parse(String(init?.body))).toEqual({ gross: '248.58', commission: '37.29', cleaning: '60.00' })
        return { body: statement({ payout: '151.29', lineCount: 1, lines: [settledLine] }) }
      },
    })
    // An old link that selected the statement in the list opens its page.
    const { router } = renderApp('/ferienvermietung/abrechnungen?statement=900')
    const user = userEvent.setup()
    await waitFor(() => expect(router.state.location.pathname).toBe('/ferienvermietung/abrechnungen/900'))
    await user.click(await screen.findByRole('button', { name: 'Buchung zuordnen' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('combobox', { name: 'Buchung' }))
    await user.click(await screen.findByRole('option', { name: /250905/ }))
    expect(within(dialog).getByLabelText('Brutto (€)')).toHaveValue('248,58')
    await user.type(within(dialog).getByLabelText('Provision (€)'), '37,29')
    await user.type(within(dialog).getByLabelText('Reinigung (€)'), '60,00')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))

    const lines = await screen.findByRole('table')
    expect(await within(lines).findByText('151,29 €', { selector: 'td:not([data-testid]) span' })).toBeInTheDocument()
    expect(within(screen.getByTestId('payout')).getByText('151,29 €')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Ferienwohnungen Nord' })).toBeInTheDocument()
  })
})

describe('Overview', () => {
  it('renders nights, occupancy and money per month', async () => {
    const months = Array.from({ length: 12 }, (_, i) => ({ month: i + 1, nights: 0, occupancy: 0, ownerNights: 0, settledNet: '0.00', plannedRent: '0.00' }))
    months[10] = { month: 11, nights: 11, occupancy: 37, ownerNights: 5, settledNet: '540.00', plannedRent: '248.58' }
    const overview: Overview = {
      unitId: 70,
      year: 2026,
      ownerLabels: [],
      months,
      total: { month: 0, nights: 11, occupancy: 3, ownerNights: 5, settledNet: '540.00', plannedRent: '248.58' },
    }
    mockApi({ ...base, 'GET /api/vacationrental/occupancy/overview': { body: overview } })
    renderApp('/ferienvermietung/auswertung?unitId=70&year=2026')
    const november = await screen.findByRole('row', { name: /November/ })
    expect(within(november).getByText('11')).toBeInTheDocument()
    expect(within(november).getByText('37 %')).toBeInTheDocument()
    expect(within(november).getByText('540,00 €')).toBeInTheDocument()
    expect(within(november).getByText('248,58 €')).toBeInTheDocument()
    expect(within(november).getByText('5')).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Eigenbelegung' })).toBeInTheDocument()
  })
})
