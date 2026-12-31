import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { categories } from '@/core/ledger/fixtures'
import { booking, statement, waldeck } from '@/modules/vacationrental/fixtures'
import type { FetchStatus, InboxItem, Mailbox, MailboxSettings } from './api'

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/categories': { body: categories },
  'GET /api/vacationrental/units': { body: [waldeck] },
  'GET /api/mail/mailboxes/fetch-status': { body: [] },
  'GET /api/vacationrental/mail/assignable-units': { body: [70] },
}

const settings: MailboxSettings = {
  host: 'imap.example.org',
  port: 993,
  username: 'anna',
  hasPassword: true,
  folders: ['Buchungen'],
  useTls: true,
  cutoffDate: '2026-11-01',
  adminExportAllowed: false,
  lastExport: null,
}

const mailbox: Mailbox = {
  id: 5,
  name: 'Vermittler',
  role: 'OWNER',
  ownerName: 'Anna Admin',
  shared: false,
  enabled: true,
  lastPollAt: '2026-11-07T10:00:00Z',
  lastError: null,
  settings,
}

const mailboxes = (...list: Mailbox[]) => ({ body: { aiEnabled: false, mailboxes: list } })

function inboxItem(overrides: Partial<InboxItem> = {}): InboxItem {
  return {
    id: 31,
    mailboxId: 5,
    mailboxName: 'Vermittler',
    canEdit: true,
    receivedAt: '2026-11-07T08:00:00Z',
    sender: 'buchung@fewoundmeer.de',
    subject: 'Neue Buchung für Haus Waldeck - Talstadt',
    handler: 'vacationrental.booking',
    kind: 'CONFIRMATION',
    source: 'Fewo & Meer',
    reference: '250903',
    subjectName: 'Haus Waldeck - Talstadt',
    parsedBy: 'RULE',
    result: 'UNASSIGNED_UNIT',
    resultDetail: 'Einheit für „Haus Waldeck - Talstadt“ zuordnen',
    linkType: null,
    linkId: null,
    retryable: true,
    ...overrides,
    // As the server reports it: what is left to do for the user.
    needsAttention:
      overrides.needsAttention ??
      ['NOT_RECOGNISED', 'FAILED', 'UNASSIGNED_UNIT', 'NOT_MATCHED', 'PERIOD_TAKEN'].includes(overrides.result ?? 'UNASSIGNED_UNIT'),
  }
}

describe('Inbox', () => {
  it('saves the mailbox without showing the password', async () => {
    let sent: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'PUT /api/mail/mailboxes/5': (init) => {
        sent = JSON.parse(String(init?.body))
        return { body: mailbox }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Einstellungen' }))
    const password = await screen.findByLabelText('Passwort')
    expect(password).toHaveValue('')
    expect(password).toHaveAttribute('placeholder', expect.stringContaining('gespeichert'))
    await user.click(screen.getByRole('button', { name: 'Speichern' }))
    expect(await screen.findByText(/KI ist ausgeschaltet/)).toBeInTheDocument()
    await waitFor(() => expect(sent).toMatchObject({ name: 'Vermittler', host: 'imap.example.org', folders: ['Buchungen'], password: '', cutoffDate: '2026-11-01' }))
  })

  it('loads the folders and saves the ticked ones', async () => {
    let asked: Record<string, unknown> | undefined
    let sent: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes({ ...mailbox, settings: { ...settings, folders: ['Buchungen', 'Alt'] } }),
      'GET /api/mail/inbox': { body: [] },
      'POST /api/mail/mailboxes/5/folders': (init) => {
        asked = JSON.parse(String(init?.body))
        return {
          body: [
            { name: 'INBOX', label: 'INBOX', depth: 0, selectable: true },
            { name: 'Archiv', label: 'Archiv', depth: 0, selectable: false },
            { name: 'Buchungen', label: 'Buchungen', depth: 0, selectable: true },
            { name: 'Buchungen/Holidu', label: 'Holidu', depth: 1, selectable: true },
          ],
        }
      },
      'PUT /api/mail/mailboxes/5': (init) => {
        sent = JSON.parse(String(init?.body))
        return { body: mailbox }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Einstellungen' }))
    const group = await screen.findByRole('group', { name: 'Ordner' })
    expect(within(group).getAllByRole('checkbox')).toHaveLength(2)
    expect(within(group).queryByText('nicht mehr vorhanden')).not.toBeInTheDocument()

    await user.click(within(group).getByRole('button', { name: 'Ordner laden' }))
    const sub = await within(group).findByRole('checkbox', { name: 'Buchungen/Holidu' })
    expect(asked).toMatchObject({ host: 'imap.example.org', port: 993, username: 'anna', password: '', useTls: true })
    expect(sub).not.toBeChecked()
    expect(within(group).getByRole('checkbox', { name: 'Buchungen' })).toBeChecked()
    expect(within(group).queryByRole('checkbox', { name: 'Archiv' })).not.toBeInTheDocument()
    expect(within(group).getByText('Archiv')).toBeInTheDocument()

    // A folder that is gone can be unticked and stays visible until then.
    const gone = within(group).getByRole('checkbox', { name: 'Alt' })
    expect(gone).toBeChecked()
    expect(within(group).getByText('nicht mehr vorhanden')).toBeInTheDocument()
    await user.click(gone)
    expect(gone).not.toBeChecked()

    await user.click(sub)
    await user.click(screen.getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toMatchObject({ folders: ['Buchungen', 'Buchungen/Holidu'] }))
  })

  it('keeps the chosen folders when the list cannot be loaded', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'POST /api/mail/mailboxes/5/folders': { status: 400, body: { detail: 'Bitte das Passwort angeben.' } },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Einstellungen' }))
    await user.click(await screen.findByRole('button', { name: 'Ordner laden' }))
    expect(await screen.findByText('Bitte das Passwort angeben.')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: 'Buchungen' })).toBeChecked()
  })

  it('starts a new mailbox with the inbox', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(),
      'GET /api/mail/inbox': { body: [] },
    })
    renderApp('/posteingang')
    expect(await screen.findByText('Noch kein Postfach eingerichtet.')).toBeInTheDocument()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Postfach hinzufügen' }))
    expect(await screen.findByRole('checkbox', { name: 'INBOX' })).toBeChecked()
  })

  it('switches the consent to the admin export and shows the last export', async () => {
    let current: Mailbox = mailbox
    const sent: unknown[] = []
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': () => mailboxes(current),
      'GET /api/mail/inbox': { body: [] },
      'PUT /api/mail/mailboxes/5/export-consent': (init) => {
        const body = JSON.parse(String(init?.body))
        sent.push(body)
        current = { ...current, settings: { ...settings, adminExportAllowed: body.allowed } }
        return { body: current }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Einstellungen' }))
    const consent = await screen.findByRole('checkbox', { name: 'Admins dürfen meine Mails pseudonymisiert exportieren' })
    expect(consent).not.toBeChecked()
    expect(screen.queryByText(/Zuletzt exportiert/)).not.toBeInTheDocument()

    await user.click(consent)
    await waitFor(() => expect(consent).toBeChecked())
    expect(sent).toEqual([{ allowed: true }])
  })

  it('shows the last admin export', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes({
        ...mailbox,
        settings: { ...settings, adminExportAllowed: true, lastExport: { at: '2026-11-19T09:30:00Z', mailCount: 42, adminName: 'Anna Admin' } },
      }),
      'GET /api/mail/inbox': { body: [] },
    })
    renderApp('/posteingang')
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Einstellungen' }))
    expect(await screen.findByText(/Zuletzt exportiert am .* · 42 Mails · von Anna Admin/)).toBeInTheDocument()
  })

  it('shows the AI notice when AI is active', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': { body: { aiEnabled: true, mailboxes: [mailbox] } },
      'GET /api/mail/inbox': { body: [] },
    })
    renderApp('/posteingang')
    expect(await screen.findByText(/samt Gastdaten an Anthropic/)).toBeInTheDocument()
  })

  it('assigns a unit to a waiting mail', async () => {
    let assigned: unknown
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [inboxItem()] },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: 'Buchungsnummer 250903' } },
      'POST /api/vacationrental/mail/31/assign': (init) => {
        assigned = JSON.parse(String(init?.body))
        return { status: 204 }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('row', { name: /Neue Buchung/ }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('Buchungsnummer 250903')).toBeInTheDocument()
    await user.click(within(dialog).getByRole('combobox', { name: /Einheit für/ }))
    await user.click(await screen.findByRole('option', { name: 'Haus Waldeck' }))
    await user.click(within(dialog).getByRole('button', { name: 'Zuordnen' }))
    await waitFor(() => expect(assigned).toEqual({ unitId: 70 }))
  })

  it('opens the booking a mail created on its own page', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [inboxItem({ result: 'BOOKING_CREATED', resultDetail: null, linkType: 'vacationrental.booking', linkId: 500 })] },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: 'Buchungsnummer 250903' } },
      'GET /api/vacationrental/bookings/500': { body: booking() },
      'GET /api/vacationrental/agencies': { body: [] },
      'GET /api/documents': { body: [] },
    })
    const { router } = renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('row', { name: /Neue Buchung/ }))
    await user.click(await within(await screen.findByRole('dialog')).findByRole('button', { name: 'Zur Buchung' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/ferienvermietung/buchungen/500'))
    expect(await screen.findByRole('link', { name: 'Zurück zum Posteingang' })).toHaveAttribute('href', '/posteingang')
  })

  it('retries a mail that was not recognised', async () => {
    let retried = false
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [inboxItem({ result: 'NOT_RECOGNISED', subject: 'Umbuchung 250905', handler: null, kind: null, retryable: true })] },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: '...' } },
      'POST /api/mail/inbox/31/retry': () => {
        retried = true
        return { body: inboxItem({ result: 'NOT_RECOGNISED', retryable: true }) }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('row', { name: /Umbuchung/ }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Erneut verarbeiten' }))
    await waitFor(() => expect(retried).toBe(true))
  })


  it('opens the original mail with a forwarded mail and offers it as .eml', async () => {
    const mail = (overrides: object) => ({
      readable: true, from: 'Erika Musterfrau <erika@example.org>', to: ['anna@example.org'], cc: [], date: '2026-11-07T08:00:00Z',
      subject: 'WG: Umbuchung 250905', html: null, text: 'Siehe unten.', forwarded: null, attachments: [], ...overrides,
    })
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [inboxItem({ result: 'NOT_RECOGNISED', subject: 'WG: Umbuchung 250905', handler: null, kind: null })] },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: '...' } },
      'GET /api/mail/inbox/31/original': {
        body: mail({ forwarded: mail({ subject: 'Umbuchung 250905', from: 'buchung@example.org', text: 'Neue Abreise 09.11.2026' }) }),
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('row', { name: /Umbuchung/ }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Original öffnen' }))
    const view = await screen.findByRole('dialog', { name: 'WG: Umbuchung 250905', description: 'E-Mail' })
    expect(await within(view).findByLabelText('Mailinhalt')).toHaveTextContent('Siehe unten.')
    const forwarded = within(view).getByRole('region', { name: 'Weitergeleitete E-Mail' })
    expect(forwarded).toHaveTextContent('buchung@example.org')
    expect(within(forwarded).getByLabelText('Inhalt der weitergeleiteten E-Mail')).toHaveTextContent('Neue Abreise 09.11.2026')
    expect(within(view).getByRole('link', { name: 'Als .eml herunterladen' })).toHaveAttribute('href', '/api/mail/inbox/31/original.eml')
  })

  it('shows module labels and "Posteingang" in the sidebar', async () => {
    mockApi({ ...base, 'GET /api/mail/mailboxes': mailboxes(mailbox), 'GET /api/mail/inbox': { body: [inboxItem()] } })
    renderApp('/posteingang')
    const row = await screen.findByRole('row', { name: /Neue Buchung/ })
    expect(within(row).getByText('Einheit zuordnen')).toBeInTheDocument()
    expect(within(row).getByText('Bestätigung')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Posteingang/ })).toHaveAttribute('href', '/posteingang')
  })

  describe('bulk actions', () => {
    const toolbar = () => screen.getByRole('toolbar', { name: 'Aktionen für die Auswahl' })

    it('ignores and deletes selected mails, and reports mails that cannot be retried', async () => {
      let items = [
        inboxItem({ id: 31, subject: 'Mail A', result: 'NOT_RECOGNISED', handler: null, retryable: true }),
        inboxItem({ id: 32, subject: 'Mail B', result: 'IGNORED', handler: null, retryable: false }),
      ]
      const retried: number[] = []
      mockApi({
        ...base,
        'GET /api/mail/mailboxes': mailboxes(mailbox),
        'GET /api/mail/inbox': () => ({ body: items }),
        'POST /api/mail/inbox/31/retry': () => {
          retried.push(31)
          return { body: items[0] }
        },
        'DELETE /api/mail/inbox/31': () => {
          items = items.filter((m) => m.id !== 31)
          return { status: 204 }
        },
        'DELETE /api/mail/inbox/32': () => {
          items = items.filter((m) => m.id !== 32)
          return { status: 204 }
        },
      })
      renderApp('/posteingang')
      const user = userEvent.setup()
      await user.click(await screen.findByRole('checkbox', { name: 'Alle auf dieser Seite auswählen' }))
      await user.click(within(toolbar()).getByRole('button', { name: 'Erneut verarbeiten' }))
      expect(await screen.findByText('1 erneut verarbeitet, 1 nicht: Die Mail kann nicht erneut verarbeitet werden')).toBeInTheDocument()
      expect(retried).toEqual([31])

      // The mail that could not be retried stays selected; select the whole page again.
      expect(within(toolbar()).getByText('1 ausgewählt')).toBeInTheDocument()
      await user.click(screen.getByRole('checkbox', { name: 'Alle auf dieser Seite auswählen' }))
      await user.click(within(toolbar()).getByRole('button', { name: 'Löschen' }))
      await user.click(within(toolbar()).getByRole('button', { name: 'Ja' }))
      expect(await screen.findByText('2 gelöscht')).toBeInTheDocument()
      await waitFor(() => expect(screen.queryByRole('row', { name: /^Mail/ })).not.toBeInTheDocument())
    })

    it('assigns one unit to several waiting booking mails', async () => {
      const assigned: number[] = []
      mockApi({
        ...base,
        'GET /api/mail/mailboxes': mailboxes(mailbox),
        'GET /api/mail/inbox': {
          body: [
            inboxItem({ id: 31, subject: 'Neue Buchung 1' }),
            inboxItem({ id: 32, subject: 'Neue Buchung 2' }),
            inboxItem({ id: 33, subject: 'Neue Buchung 3', result: 'BOOKING_CREATED', resultDetail: null }),
          ],
        },
        'POST /api/vacationrental/mail/31/assign': () => (assigned.push(31), { status: 204 }),
        'POST /api/vacationrental/mail/32/assign': () => (assigned.push(32), { status: 204 }),
      })
      renderApp('/posteingang')
      const user = userEvent.setup()
      await user.click(await screen.findByRole('checkbox', { name: 'Alle auf dieser Seite auswählen' }))
      await user.click(within(toolbar()).getByRole('button', { name: 'Einheit zuordnen' }))
      const dialog = await screen.findByRole('dialog', { name: 'Einheit zuordnen' })
      expect(within(dialog).getByText(/2 Mails warten auf eine Einheit/)).toBeInTheDocument()
      await user.click(within(dialog).getByRole('combobox', { name: 'Einheit' }))
      await user.click(await screen.findByRole('option', { name: 'Haus Waldeck' }))
      await user.click(within(dialog).getByRole('button', { name: 'Zuordnen' }))
      expect(await screen.findByText('2 zugeordnet, 1 nicht: Die Mail wartet nicht auf eine Einheit')).toBeInTheDocument()
      expect(assigned.sort()).toEqual([31, 32])
    })
  })
})

describe('Fetching older mails', () => {
  afterEach(() => {
    vi.useRealTimers()
  })

  function today() {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2026, 10, 18, 12, 0))
  }

  const running: FetchStatus = {
    mailboxId: 5,
    kind: 'OLDER',
    from: '2023-01-01',
    total: 400,
    checked: 120,
    created: 35,
    state: 'RUNNING',
    error: null,
    startedAt: '2026-11-18T11:00:00Z',
    finishedAt: null,
  }

  it('jumps back several years with a quick range', async () => {
    today()
    let sent: unknown
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'POST /api/mail/mailboxes/5/fetch-older': (init) => {
        sent = JSON.parse(String(init?.body))
        return { status: 202, body: { ...running, from: '2021-11-18', total: null, checked: 0, created: 0 } }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Ältere Mails' }))
    const fetchOlder = await screen.findByRole('button', { name: 'Ältere Mails abrufen' })
    expect(fetchOlder).toBeDisabled()
    expect(screen.getByText(/Bereits abgerufene Mails werden übersprungen/)).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: '5 Jahre' }))
    expect(screen.getByLabelText('Ältere Mails ab')).toHaveValue('18.11.2021')
    await user.click(fetchOlder)
    await waitFor(() => expect(sent).toEqual({ from: '2021-11-18' }))
    expect(await screen.findByText('Mails ab 18.11.2021: Postfach wird durchsucht …')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Jetzt abrufen' })).toBeDisabled()
  })

  it('accepts a typed date and explains invalid ones', async () => {
    today()
    mockApi({ ...base, 'GET /api/mail/mailboxes': mailboxes(mailbox), 'GET /api/mail/inbox': { body: [] } })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Ältere Mails' }))
    const field = await screen.findByLabelText('Ältere Mails ab')
    const fetchOlder = screen.getByRole('button', { name: 'Ältere Mails abrufen' })

    await user.type(field, '01.03.20')
    await user.tab()
    expect(screen.getByText('Bitte ein gültiges Datum eingeben.')).toBeInTheDocument()
    expect(fetchOlder).toBeDisabled()

    await user.type(field, '23')
    expect(field).toHaveValue('01.03.2023')
    expect(fetchOlder).toBeEnabled()
    expect(screen.queryByText('Bitte ein gültiges Datum eingeben.')).not.toBeInTheDocument()

    await user.clear(field)
    await user.type(field, '01.01.2027')
    expect(screen.getByText('Das Datum darf nicht in der Zukunft liegen.')).toBeInTheDocument()
    expect(fetchOlder).toBeDisabled()
  })

  it('picks month and year in the calendar directly', async () => {
    today()
    mockApi({ ...base, 'GET /api/mail/mailboxes': mailboxes(mailbox), 'GET /api/mail/inbox': { body: [] } })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Ältere Mails' }))
    await user.click(await screen.findByRole('button', { name: 'Kalender öffnen: Ältere Mails ab' }))
    const dialog = await screen.findByRole('dialog')
    const [month, year] = await within(dialog).findAllByRole('combobox')
    await user.selectOptions(year, '2022')
    await user.selectOptions(month, '0')
    await user.click(within(dialog).getByRole('button', { name: /15\. Januar 2022/ }))
    expect(screen.getByLabelText('Ältere Mails ab')).toHaveValue('15.01.2022')
    expect(screen.getByRole('button', { name: 'Ältere Mails abrufen' })).toBeEnabled()
    // The calendar with its month and year lists renders slowly on CI runners.
  }, 15_000)

  it('shows the progress of a running fetch and its result', async () => {
    let status: FetchStatus = running
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'GET /api/mail/mailboxes/fetch-status': () => ({ body: [status] }),
    })
    renderApp('/posteingang')
    expect(await screen.findByText('Mails ab 01.01.2023: 120 von 400 geprüft, 35 neu')).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Fortschritt des Abrufs' })).toHaveAttribute('value', '120')
    expect(screen.getByRole('button', { name: 'Jetzt abrufen' })).toBeDisabled()

    status = { ...running, checked: 400, created: 90, state: 'DONE', finishedAt: '2026-11-18T11:05:00Z' }
    expect(await screen.findByText('Abruf abgeschlossen: 90 neue Mails', {}, { timeout: 4000 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Jetzt abrufen' })).toBeEnabled()
  })

  it('reports a fetch that is already running', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'POST /api/mail/mailboxes/5/poll': { status: 409, body: { detail: 'Es läuft bereits ein Abruf.' } },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Jetzt abrufen' }))
    expect(await screen.findByText('Es läuft bereits ein Abruf.')).toBeInTheDocument()
  })
})

describe('Sorting and filtering the inbox', () => {
  const items = [
    inboxItem({ id: 1, subject: 'Neue Buchung Bravo', receivedAt: '2025-03-10T08:00:00Z', result: 'BOOKING_CREATED' }),
    inboxItem({ id: 2, subject: 'Alpha Storno', receivedAt: '2025-06-01T08:00:00Z', result: 'NOT_RECOGNISED', handler: null, kind: null, source: null, sender: 'info@example.org' }),
    inboxItem({ id: 3, subject: 'Charlie Anfrage', receivedAt: '2026-11-07T08:00:00Z', result: 'UNASSIGNED_UNIT' }),
    inboxItem({ id: 4, subject: 'Delta Werbung', receivedAt: '2026-11-08T08:00:00Z', result: 'IGNORED', handler: null, kind: null, source: null, sender: 'news@example.org' }),
  ]
  const subjects = () =>
    screen.getAllByRole('row', { name: /^Mail / }).map((r) => r.getAttribute('aria-label')?.replace('Mail ', ''))

  function setUp() {
    mockApi({ ...base, 'GET /api/mail/mailboxes': mailboxes(mailbox), 'GET /api/mail/inbox': { body: items } })
  }

  it('shows the newest mails first and sorts by any column', async () => {
    setUp()
    renderApp('/posteingang')
    const user = userEvent.setup()
    await screen.findByRole('row', { name: 'Mail Delta Werbung' })
    expect(subjects()).toEqual(['Delta Werbung', 'Charlie Anfrage', 'Alpha Storno', 'Neue Buchung Bravo'])
    await user.click(screen.getByRole('button', { name: 'Betreff' }))
    expect(subjects()).toEqual(['Alpha Storno', 'Charlie Anfrage', 'Delta Werbung', 'Neue Buchung Bravo'])
    expect(screen.getByRole('columnheader', { name: 'Betreff' })).toHaveAttribute('aria-sort', 'ascending')
    await user.click(screen.getByRole('button', { name: 'Betreff' }))
    expect(subjects()).toEqual(['Neue Buchung Bravo', 'Delta Werbung', 'Charlie Anfrage', 'Alpha Storno'])
  })

  it('shows only open mails with the quick filter and combines filters', async () => {
    setUp()
    renderApp('/posteingang')
    const user = userEvent.setup()
    await screen.findByRole('row', { name: 'Mail Delta Werbung' })
    await user.click(screen.getByRole('button', { name: 'Offen' }))
    expect(subjects()).toEqual(['Charlie Anfrage', 'Alpha Storno'])

    await user.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }))
    expect(subjects()).toHaveLength(4)
    await user.click(screen.getByRole('combobox', { name: 'Absender' }))
    await user.click(await screen.findByRole('option', { name: 'Fewo & Meer' }))
    await user.type(screen.getByLabelText('Eingang von'), '01.01.2025')
    await user.type(screen.getByLabelText('Eingang bis'), '31.12.2025')
    expect(subjects()).toEqual(['Neue Buchung Bravo'])

    await user.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }))
    await user.type(screen.getByLabelText('Betreff'), 'storno')
    expect(subjects()).toEqual(['Alpha Storno'])
  })

  it('keeps filters and sorting in the address', async () => {
    setUp()
    renderApp('/posteingang?ergebnis=offen&sort=source,asc')
    await screen.findByRole('row', { name: 'Mail Charlie Anfrage' })
    expect(subjects()).toEqual(['Charlie Anfrage', 'Alpha Storno'])
    expect(screen.getByRole('button', { name: 'Offen' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('columnheader', { name: 'Absender' })).toHaveAttribute('aria-sort', 'ascending')
  })

  it('clears the selection when the filter changes', async () => {
    setUp()
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('checkbox', { name: 'Alle auf dieser Seite auswählen' }))
    expect(screen.getByRole('toolbar', { name: 'Aktionen für die Auswahl' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Offen' }))
    expect(screen.queryByRole('toolbar', { name: 'Aktionen für die Auswahl' })).not.toBeInTheDocument()
  })
})

describe('Owner block mails', () => {
  it('shows the owner use created from an owner block notice', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': {
        body: [inboxItem({ subject: 'Eigentümerblockung 275001, Haus Waldeck - Talstadt', kind: 'OWNER_BLOCK', result: 'OWNER_USE_CREATED', linkType: 'vacationrental.booking', linkId: 504, retryable: false })],
      },
    })
    renderApp('/posteingang')
    const row = await screen.findByRole('row', { name: /Eigentümerblockung 275001/ })
    expect(within(row).getByText('Eigenbelegung angelegt')).toBeInTheDocument()
    expect(within(row).getByText('Eigentümerblockung')).toBeInTheDocument()
  })
})

describe('Ticket receipts', () => {
  it('shows an agency ticket receipt as ignored', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': {
        body: [inboxItem({ subject: '[#ABC-123-45678]: Eigentümerblockung', kind: 'TICKET_RECEIPT', result: 'IGNORED', source: 'Fewo & Meer', reference: 'ABC-123-45678' })],
      },
    })
    renderApp('/posteingang')
    const row = await screen.findByRole('row', { name: /ABC-123-45678/ })
    expect(within(row).getByText('Ignoriert')).toBeInTheDocument()
    expect(within(row).getByText('Eingangsbestätigung')).toBeInTheDocument()
  })
})

describe('Extension notices', () => {
  it('shows an extension notice that proposed a change', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': {
        body: [inboxItem({ subject: '[#XYZ-111-22222]: Information über eine Verlängerungsbuchung', kind: 'EXTENSION', result: 'CHANGE_PROPOSED', source: 'Fewo & Meer', linkType: 'vacationrental.booking', linkId: 505 })],
      },
    })
    renderApp('/posteingang')
    const row = await screen.findByRole('row', { name: /Verlängerungsbuchung/ })
    expect(within(row).getByText('Änderung vorgeschlagen')).toBeInTheDocument()
    expect(within(row).getByText('Verlängerung')).toBeInTheDocument()
  })

  it('shows a statement mail and opens the statement it created', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': {
        body: [
          inboxItem({
            subject: 'Ihre Abrechnung für März 2027 - Haus Waldeck - Talstadt',
            kind: 'STATEMENT',
            result: 'STATEMENT_CREATED',
            resultDetail: null,
            reference: 'R-2027-03',
            linkType: 'vacationrental.statement',
            linkId: 900,
            retryable: false,
          }),
        ],
      },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: 'anbei erhalten Sie die Abrechnung' } },
      'GET /api/vacationrental/statements/900': { body: statement() },
      'GET /api/documents': { body: [] },
    })
    const { router } = renderApp('/posteingang')
    const user = userEvent.setup()
    const row = await screen.findByRole('row', { name: /Ihre Abrechnung/ })
    expect(within(row).getByText('Abrechnung angelegt')).toBeInTheDocument()
    expect(within(row).getByText('Abrechnung')).toBeInTheDocument()
    await user.click(row)
    await user.click(await within(await screen.findByRole('dialog')).findByRole('button', { name: 'Zur Abrechnung' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/ferienvermietung/abrechnungen/900'))
  })
})

describe('Several and shared mailboxes', () => {
  const shared: Mailbox = { ...mailbox, id: 6, name: 'Büro', role: 'VIEWER', ownerName: 'Erika Musterfrau', shared: true, settings: null }

  it('adds a further mailbox', async () => {
    let sent: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'POST /api/mail/mailboxes': (init) => {
        sent = JSON.parse(String(init?.body))
        return { status: 201, body: { ...mailbox, id: 7 } }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Postfach hinzufügen' }))
    const dialog = await screen.findByRole('dialog', { name: 'Postfach hinzufügen' })
    await user.type(within(dialog).getByLabelText('Name'), 'Rechnungen')
    await user.type(within(dialog).getByLabelText('IMAP-Server'), 'imap.example.org')
    await user.type(within(dialog).getByLabelText('Benutzername'), 'rechnungen')
    await user.type(within(dialog).getByLabelText('Passwort'), 'geheim')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toMatchObject({ name: 'Rechnungen', username: 'rechnungen', folders: ['INBOX'] }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('removes a mailbox after confirming', async () => {
    let list = [mailbox]
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': () => mailboxes(...list),
      'GET /api/mail/inbox': { body: [inboxItem({ mailboxId: null, mailboxName: null })] },
      'DELETE /api/mail/mailboxes/5': () => {
        list = []
        return { status: 204 }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    expect(await screen.findByRole('cell', { name: 'Entferntes Postfach' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Einstellungen' }))
    await user.click(await screen.findByRole('button', { name: 'Postfach entfernen' }))
    await user.click(screen.getByRole('button', { name: 'Ja' }))
    expect(await screen.findByText('Noch kein Postfach eingerichtet.')).toBeInTheDocument()
  })

  it('offers no actions in a mailbox shared for reading', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(shared),
      'GET /api/mail/inbox': { body: [inboxItem({ mailboxId: 6, mailboxName: 'Büro', canEdit: false })] },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: 'Hallo' } },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    const row = await screen.findByRole('listitem', { name: 'Postfach Büro' })
    expect(row).toHaveTextContent('Von Erika Musterfrau')
    expect(within(row).getByText('Lesen')).toBeInTheDocument()
    expect(within(row).getAllByRole('button').map((b) => b.textContent)).toEqual(['Freigaben'])
    expect(screen.queryByRole('checkbox', { name: 'Alle auf dieser Seite auswählen' })).not.toBeInTheDocument()
    await user.click(await screen.findByRole('row', { name: /Neue Buchung/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByRole('button', { name: 'Original öffnen' })).toBeInTheDocument()
    for (const name of ['Erneut verarbeiten', 'Ignorieren', 'Löschen', 'Zuordnen']) {
      expect(within(dialog).queryByRole('button', { name })).not.toBeInTheDocument()
    }
  })

  it('lets an editor fetch and work, and says that deleting is for everyone', async () => {
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes({ ...shared, role: 'EDITOR' }),
      'GET /api/mail/inbox': { body: [inboxItem({ mailboxId: 6, mailboxName: 'Büro' })] },
      'GET /api/mail/inbox/31/text': { body: { id: 31, subject: 'x', text: 'Hallo' } },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    const row = await screen.findByRole('listitem', { name: 'Postfach Büro' })
    expect(within(row).getByRole('button', { name: 'Jetzt abrufen' })).toBeEnabled()
    expect(within(row).queryByRole('button', { name: 'Einstellungen' })).not.toBeInTheDocument()
    await user.click(await screen.findByRole('row', { name: /Neue Buchung/ }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Löschen' }))
    expect(within(dialog).getByText(/für alle löschen, die dieses Postfach sehen/)).toBeInTheDocument()
  })

  it('shares a mailbox for reading or editing only', async () => {
    let invited: unknown
    const shares = [{ userId: 1, username: 'admin', displayName: 'Anna Admin', role: 'OWNER' }]
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox),
      'GET /api/mail/inbox': { body: [] },
      'GET /api/shares/mailbox/5': { body: { myRole: 'OWNER', canManage: true, shares } },
      'GET /api/users/search': { body: [{ id: 2, username: 'bert', displayName: 'Bert Benutzer' }] },
      'POST /api/shares/mailbox/5': (init) => {
        invited = JSON.parse(String(init?.body))
        return { body: { myRole: 'OWNER', canManage: true, shares } }
      },
    })
    renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Freigaben' }))
    const dialog = await screen.findByRole('dialog', { name: 'Freigaben: Vermittler' })
    expect(within(dialog).getByText(/sieht alle Mails dieses Postfachs samt Gastdaten/)).toBeInTheDocument()
    // The owner's role is fixed.
    expect(await within(dialog).findByText('Vollzugriff')).toBeInTheDocument()
    expect(within(dialog).queryByRole('combobox', { name: 'Rolle von Anna Admin' })).not.toBeInTheDocument()
    await user.click(within(dialog).getByRole('combobox', { name: 'Rolle für Einladung' }))
    expect((await screen.findAllByRole('option')).map((o) => o.textContent)).toEqual(['Lesen', 'Bearbeiten'])
    await user.click(screen.getByRole('option', { name: 'Bearbeiten' }))
    await user.click(within(dialog).getByRole('combobox', { name: 'Benutzer einladen' }))
    await user.type(await screen.findByPlaceholderText('Name oder Benutzername'), 'be')
    await user.click(await screen.findByRole('option', { name: /Bert Benutzer/ }))
    await user.click(within(dialog).getByRole('button', { name: 'Einladen' }))
    await waitFor(() => expect(invited).toEqual({ userId: 2, role: 'EDITOR' }))
  })

  it('filters by mailbox and skips read-only mails in bulk actions', async () => {
    const ignored: string[] = []
    mockApi({
      ...base,
      'GET /api/mail/mailboxes': mailboxes(mailbox, shared),
      'GET /api/mail/inbox': {
        body: [inboxItem({ id: 1, subject: 'Eigene' }), inboxItem({ id: 2, subject: 'Fremde', mailboxId: 6, mailboxName: 'Büro', canEdit: false })],
      },
      'POST /api/mail/inbox/1/ignore': () => (ignored.push('1'), { body: {} }),
    })
    const { router } = renderApp('/posteingang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('checkbox', { name: 'Alle auf dieser Seite auswählen' }))
    await user.click(within(screen.getByRole('toolbar', { name: 'Aktionen für die Auswahl' })).getByRole('button', { name: 'Ignorieren' }))
    expect(await screen.findByText('1 ignoriert, 1 nicht: Dafür fehlt die Berechtigung auf dem Postfach')).toBeInTheDocument()
    expect(ignored).toEqual(['1'])

    await user.click(screen.getByRole('combobox', { name: 'Postfach' }))
    await user.click(await screen.findByRole('option', { name: 'Büro' }))
    expect(router.state.location.search).toBe('?postfach=6')
    expect(screen.getByRole('row', { name: 'Mail Fremde' })).toBeInTheDocument()
    expect(screen.queryByRole('row', { name: 'Mail Eigene' })).not.toBeInTheDocument()
  })
})
