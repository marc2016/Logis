import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { categories } from '@/core/ledger/fixtures'
import type { FieldLocation, SourceText } from './api'
import { booking, statement, waldeck } from './fixtures'

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/categories': { body: categories },
  'GET /api/vacationrental/units': { body: [waldeck] },
  'GET /api/vacationrental/agencies': { body: [] },
  'GET /api/documents': { body: [] },
}

const SUBJECT = 'Neue Buchung für Haus Waldeck - Talstadt'
const TEXT = 'Buchungsnummer\t250905\nAnreise\t06.11.2026\nAbreise\t08.11.2026\nName\tErika Musterfrau'
const CHANGE = 'Ihre Buchung 250905 wurde geändert.\nAbreise\t09.11.2026'

function at(sourceId: number, text: string, value: string, sourceValue: string, differs = false, part: FieldLocation['part'] = 'TEXT'): FieldLocation {
  const start = text.indexOf(value)
  return { sourceId, part, start, end: start + value.length, sourceValue, differs }
}

function source(id: number, label: string, text: string): SourceText {
  return { id, label, sender: 'buchung@example.org', receivedAt: '2026-11-06T11:15:00Z', subject: SUBJECT, text }
}

/** An imported booking whose guest name was corrected by hand, with a proposed new departure from a second mail. */
const imported = booking({
  guest: { name: 'Erika Muster-Frau', street: null, postalCode: null, city: null, country: null, phone: null, email: null },
  agency: { id: 1, name: 'Fewo & Meer', archived: false },
  reviewState: 'CHANGE',
  proposal: { type: 'CHANGE', arrival: null, departure: '2026-11-09', adults: null, children: null, pets: null, expectedRent: null, guest: null },
  sources: [
    { id: 1, documentId: 41, kind: 'MAIL', label: 'Fewo & Meer Buchungsbestätigung', receivedAt: '2026-11-06T11:15:00Z' },
    { id: 2, documentId: 42, kind: 'MAIL', label: 'Fewo & Meer Änderung', receivedAt: '2026-11-07T09:00:00Z' },
  ],
  locations: {
    externalRef: at(1, TEXT, '250905', '250905'),
    propertyName: at(1, SUBJECT, 'Haus Waldeck - Talstadt', 'Haus Waldeck - Talstadt', false, 'SUBJECT'),
    arrival: at(1, TEXT, '06.11.2026', '2026-11-06'),
    departure: at(1, TEXT, '08.11.2026', '2026-11-08'),
    guestName: at(1, TEXT, 'Erika Musterfrau', 'Erika Musterfrau', true),
  },
  proposalLocations: { departure: at(2, CHANGE, '09.11.2026', '2026-11-09') },
})

function api(current = imported) {
  return {
    ...base,
    'GET /api/vacationrental/bookings/500': { body: current },
    'GET /api/vacationrental/bookings/500/sources/1': { body: source(1, 'Fewo & Meer Buchungsbestätigung', TEXT) },
    'GET /api/vacationrental/bookings/500/sources/2': { body: source(2, 'Fewo & Meer Änderung', CHANGE) },
  }
}

const activeMark = () => document.querySelector<HTMLElement>('mark[data-active="true"]')

describe('Booking page', () => {
  it('highlights the important details in its header', async () => {
    mockApi(api())
    renderApp('/ferienvermietung/buchungen/500')
    expect(await screen.findByRole('heading', { name: 'Erika Muster-Frau' })).toBeInTheDocument()
    const details = screen.getByLabelText('Wichtige Angaben')
    expect(details).toHaveTextContent('06.11.2026 – 08.11.2026 · 2 Nächte')
    expect(details).toHaveTextContent('Haus Waldeck')
    expect(details).toHaveTextContent('Fewo & Meer')
    expect(details).toHaveTextContent('Nr. 250905')
    expect(details).toHaveTextContent('248,58 €')
    expect(screen.getByText('zu prüfen')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Zurück zu Buchungen' })).toHaveAttribute('href', '/ferienvermietung/buchungen')
  })

  it('shows where a field comes from and focuses a field from its passage', async () => {
    mockApi(api())
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    const panel = await screen.findByRole('region', { name: 'Quelle' })
    // The newest source is shown first.
    expect(await within(panel).findByText('Ihre Buchung 250905 wurde geändert.', { exact: false })).toBeInTheDocument()

    await user.click(screen.getByLabelText('Anreise'))
    await waitFor(() => expect(activeMark()).toHaveTextContent('06.11.2026'))
    expect(activeMark()).toHaveAttribute('data-fields', 'arrival')
    expect(within(panel).getByRole('tab', { name: /Buchungsbestätigung/ })).toHaveAttribute('aria-selected', 'true')
    expect(within(panel).getByLabelText('Betreff').querySelector('mark')).toHaveTextContent('Haus Waldeck - Talstadt')

    await user.click(within(panel).getByText('Erika Musterfrau'))
    expect(screen.getByLabelText('Name')).toHaveFocus()
    expect(activeMark()).toHaveTextContent('Erika Musterfrau')
  })

  it('opens the original mail of the selected source', async () => {
    const mail = (subject: string) => ({
      body: { readable: true, from: 'Fewo & Meer <buchung@example.org>', to: ['anna@example.org'], cc: [], date: '2026-11-06T11:15:00Z', subject, html: null, text: TEXT, forwarded: null, attachments: [] },
    })
    mockApi({
      ...api(),
      'GET /api/documents/41/mail': mail(SUBJECT),
      'GET /api/documents/42/mail': mail('Änderung Ihrer Buchung 250905'),
    })
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    const panel = await screen.findByRole('region', { name: 'Quelle' })

    // The newest source is selected: its own mail opens.
    await user.click(within(panel).getByRole('button', { name: 'Original öffnen' }))
    let dialog = await screen.findByRole('dialog', { name: 'Änderung Ihrer Buchung 250905' })
    expect(within(dialog).getByRole('link', { name: 'Als .eml herunterladen' })).toHaveAttribute('href', '/api/documents/42')
    await user.keyboard('{Escape}')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

    await user.click(within(panel).getByRole('tab', { name: /Buchungsbestätigung/ }))
    await user.click(within(panel).getByRole('button', { name: 'Original öffnen' }))
    dialog = await screen.findByRole('dialog', { name: SUBJECT })
    expect(await within(dialog).findByText('Fewo & Meer <buchung@example.org>')).toBeInTheDocument()
    expect(within(dialog).getByRole('link', { name: 'Als .eml herunterladen' })).toHaveAttribute('href', '/api/documents/41')
    await user.keyboard('{Escape}')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(within(panel).getByRole('tab', { name: /Buchungsbestätigung/ })).toHaveAttribute('aria-selected', 'true')
  })

  it('marks a value edited by hand with the value from the mail', async () => {
    mockApi(api())
    renderApp('/ferienvermietung/buchungen/500')
    const name = (await screen.findByLabelText('Name')).closest('[data-field]') as HTMLElement
    expect(within(name).getByText('weicht vom Dokument ab · laut Dokument: Erika Musterfrau')).toBeInTheDocument()
    const arrival = screen.getByLabelText('Anreise').closest('[data-field]') as HTMLElement
    expect(within(arrival).queryByText(/weicht vom Dokument ab/)).not.toBeInTheDocument()
  })

  it('shows a proposed value in the mail that proposes it', async () => {
    mockApi(api())
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    const diff = await screen.findByRole('table', { name: 'Vorgeschlagene Änderung' })
    await user.click(screen.getByLabelText('Anreise'))
    await user.click(within(diff).getByRole('button', { name: '09.11.2026' }))
    await waitFor(() => expect(activeMark()).toHaveTextContent('09.11.2026'))
    expect(screen.getByRole('tab', { name: /Änderung/ })).toHaveAttribute('aria-selected', 'true')
  })

  it('says so for a booking that does not exist', async () => {
    mockApi({ ...base, 'GET /api/vacationrental/bookings/404': { status: 404, body: { detail: 'Buchung nicht gefunden' } } })
    renderApp('/ferienvermietung/buchungen/404')
    expect(await screen.findByRole('alert')).toHaveTextContent('Buchung nicht gefunden')
  })

  it('returns to the filtered list it was opened from', async () => {
    mockApi({
      ...api(booking()),
      'GET /api/vacationrental/bookings': { body: { items: [booking()], page: 0, size: 50, totalItems: 1 } },
    })
    const { router } = renderApp('/ferienvermietung/buchungen?propertyId=7')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('row', { name: /Buchung 250905/ }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/ferienvermietung/buchungen/500'))
    expect(await screen.findByRole('link', { name: 'Zurück zu Buchungen' })).toHaveAttribute('href', '/ferienvermietung/buchungen?propertyId=7')
    // A booking recorded by hand has no source.
    expect(screen.getByText('Keine Quelle – die Buchung wurde von Hand erfasst.')).toBeInTheDocument()
  })

  it('opens a stored booking mail in the mail view with a safe frame and its attachments', async () => {
    mockApi({
      ...api(),
      'GET /api/documents': {
        body: [{ id: 41, fileName: 'Buchung 250905.eml', contentType: 'message/rfc822', sizeBytes: 5120, createdAt: '2026-11-06T11:15:00Z', category: null }],
      },
      'GET /api/documents/41/mail': {
        body: {
          readable: true,
          from: 'Fewo & Meer <buchung@example.org>',
          to: ['anna@example.org'],
          cc: [],
          date: '2026-11-06T11:15:00Z',
          subject: SUBJECT,
          html: '<table><tr><td>Buchungsnummer</td><td>250905</td></tr></table>',
          text: TEXT,
          forwarded: null,
          attachments: [
            { index: 0, fileName: 'Bestaetigung.pdf', sizeBytes: 2048, contentType: 'application/pdf', inline: true },
            { index: 1, fileName: 'Daten.xlsx', sizeBytes: 1024, contentType: 'application/octet-stream', inline: false },
          ],
        },
      },
    })
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Buchung 250905.eml öffnen' }))
    const dialog = await screen.findByRole('dialog', { name: SUBJECT })
    expect(await within(dialog).findByText('Fewo & Meer <buchung@example.org>')).toBeInTheDocument()
    const frame = within(dialog).getByTitle('Mailinhalt')
    expect(frame).toHaveAttribute('sandbox', 'allow-popups allow-popups-to-escape-sandbox')
    expect(frame.getAttribute('srcdoc')).toContain('<td>250905</td>')
    const attachments = within(dialog).getByRole('region', { name: 'Anhänge' })
    const pdf = within(attachments).getByRole('link', { name: /Bestaetigung\.pdf/ })
    expect(pdf).toHaveAttribute('href', '/api/documents/41/mail/attachments/0?inline=true')
    expect(pdf).toHaveAttribute('target', '_blank')
    const other = within(attachments).getByRole('link', { name: /Daten\.xlsx/ })
    expect(other).toHaveAttribute('href', '/api/documents/41/mail/attachments/1')
    expect(other).toHaveAttribute('download', 'Daten.xlsx')
    expect(within(dialog).getByRole('link', { name: 'Als .eml herunterladen' })).toHaveAttribute('href', '/api/documents/41')
  })

  it('explains a mail document that cannot be read', async () => {
    mockApi({
      ...api(),
      'GET /api/documents': {
        body: [{ id: 42, fileName: 'kaputt.eml', contentType: 'message/rfc822', sizeBytes: 10, createdAt: '2026-11-06T11:15:00Z', category: null }],
      },
      'GET /api/documents/42/mail': {
        body: { readable: false, from: null, to: [], cc: [], date: null, subject: null, html: null, text: null, forwarded: null, attachments: [] },
      },
    })
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'kaputt.eml öffnen' }))
    const dialog = await screen.findByRole('dialog', { name: 'kaputt.eml' })
    expect(await within(dialog).findByText('Die E-Mail konnte nicht gelesen werden.')).toBeInTheDocument()
    expect(within(dialog).getByRole('link', { name: 'Als .eml herunterladen' })).toHaveAttribute('href', '/api/documents/42')
  })

  it('offers the mail to the managing agency on the page of an owner use', async () => {
    const owner = booking({ kind: 'OWNER', guest: null, sources: [], locations: {}, proposalLocations: {}, agency: { id: 5, name: 'VVV Talstadt', archived: false } })
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings/500': { body: owner },
      'GET /api/vacationrental/bookings/500/block-request': {
        body: { agency: { id: 5, name: 'VVV Talstadt', contactEmail: null }, subject: 'Eigentümerblockung Haus Waldeck: 09.06.2027 – 14.06.2027', text: 'Guten Tag,' },
      },
    })
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Mail an Verwalter' }))
    const dialog = await screen.findByRole('dialog', { name: 'Mail an Verwalter' })
    expect(await within(dialog).findByText('Keine Kontaktadresse für VVV Talstadt')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Betreff')).toHaveValue('Eigentümerblockung Haus Waldeck: 09.06.2027 – 14.06.2027')
    expect(within(dialog).getByRole('button', { name: 'Text kopieren' })).toBeInTheDocument()
  })

  it('offers no mail to the agency for a guest booking', async () => {
    mockApi(api())
    renderApp('/ferienvermietung/buchungen/500')
    expect(await screen.findByRole('heading', { name: 'Erika Muster-Frau' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mail an Verwalter' })).not.toBeInTheDocument()
  })

  it('offers no mail to the agency to a viewer of an owner use', async () => {
    mockApi({ ...base, 'GET /api/vacationrental/bookings/500': { body: booking({ kind: 'OWNER', guest: null, canEdit: false }) } })
    renderApp('/ferienvermietung/buchungen/500')
    expect(await screen.findByRole('heading', { name: 'Eigenbelegung' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mail an Verwalter' })).not.toBeInTheDocument()
  })

  it('links a settled booking to its statement and back', async () => {
    mockApi({
      ...api(booking({ status: 'SETTLED', statementId: 900 })),
      'GET /api/vacationrental/statements/900': { body: statement({ id: 900 }) },
      'GET /api/documents': { body: [] },
    })
    const { router } = renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    const link = await within(await screen.findByLabelText('Wichtige Angaben')).findByRole('link', { name: 'Abrechnung ansehen' })
    expect(link).toHaveAttribute('href', '/ferienvermietung/abrechnungen/900')
    await user.click(link)
    await waitFor(() => expect(router.state.location.pathname).toBe('/ferienvermietung/abrechnungen/900'))
    expect(await screen.findByRole('link', { name: 'Zurück zur Buchung' })).toHaveAttribute('href', '/ferienvermietung/buchungen/500')
  })

  it('links a cancelled booking with a cancellation payout', async () => {
    mockApi(api(booking({ status: 'CANCELLED', statementId: 901 })))
    renderApp('/ferienvermietung/buchungen/500')
    expect(await screen.findByRole('link', { name: 'Abrechnung ansehen' })).toHaveAttribute('href', '/ferienvermietung/abrechnungen/901')
  })

  it('shows no statement link for a planned booking', async () => {
    mockApi(api(booking({ status: 'PLANNED', statementId: null })))
    renderApp('/ferienvermietung/buchungen/500')
    expect(await screen.findByLabelText('Wichtige Angaben')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Abrechnung ansehen' })).not.toBeInTheDocument()
  })
})
