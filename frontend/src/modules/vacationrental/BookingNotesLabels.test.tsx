import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { booking, waldeck } from './fixtures'

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/vacationrental/units': { body: [waldeck] },
  'GET /api/vacationrental/agencies': { body: [] },
  'GET /api/documents': { body: [] },
}

describe('Booking notes and owner use labels', () => {
  it('saves a note on a guest booking', async () => {
    let sent: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings/500': { body: booking() },
      'PUT /api/vacationrental/bookings/500': (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { body: booking({ note: 'Anreise gegen 20 Uhr', version: 1 }) }
      },
    })
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Notiz'), 'Anreise gegen 20 Uhr')
    // Guest bookings show no label picker.
    expect(screen.queryByLabelText('Wer war da?')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toMatchObject({ note: 'Anreise gegen 20 Uhr', labels: [] }))
  })

  it('chooses a known label and adds a new one for an owner use', async () => {
    let sent: Record<string, unknown> | undefined
    const owner = booking({ kind: 'OWNER', guest: null, adults: 0, expectedRent: null, labels: ['Familie A'] })
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings/500': { body: owner },
      'GET /api/vacationrental/units/70/owner-labels': { body: ['Familie A', 'Freunde B', 'Nachbarn'] },
      'PUT /api/vacationrental/bookings/500': (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { body: owner }
      },
    })
    renderApp('/ferienvermietung/buchungen/500')
    const user = userEvent.setup()
    const chosen = await screen.findByRole('list', { name: 'Gewählte Labels' })
    expect(within(chosen).getByText('Familie A')).toBeInTheDocument()
    const known = await screen.findByLabelText('Bekannte Labels')
    expect(within(known).queryByRole('button', { name: 'Familie A' })).not.toBeInTheDocument()
    await user.click(within(known).getByRole('button', { name: 'Freunde B' }))
    // Another spelling of a known label takes the stored one.
    await user.type(screen.getByLabelText('Wer war da?'), 'nachbarn{Enter}')
    await user.type(screen.getByLabelText('Wer war da?'), 'Oma Gerda{Enter}')
    await user.click(screen.getByRole('button', { name: 'Familie A entfernen' }))
    await user.click(screen.getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent).toMatchObject({ labels: ['Freunde B', 'Nachbarn', 'Oma Gerda'] }))
  })

  it('shows viewers the note and labels without editing', async () => {
    mockApi({
      ...base,
      'GET /api/vacationrental/bookings/500': {
        body: booking({ kind: 'OWNER', guest: null, canEdit: false, note: 'Heizung prüfen', labels: ['Familie A'] }),
      },
      'GET /api/vacationrental/units/70/owner-labels': { body: ['Familie A'] },
    })
    renderApp('/ferienvermietung/buchungen/500')
    expect(await screen.findByLabelText('Notiz')).toHaveValue('Heizung prüfen')
    expect(screen.getByLabelText('Notiz')).toHaveAttribute('readonly')
    expect(within(screen.getByRole('list', { name: 'Gewählte Labels' })).getByText('Familie A')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Familie A entfernen' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Speichern' })).not.toBeInTheDocument()
  })
})
