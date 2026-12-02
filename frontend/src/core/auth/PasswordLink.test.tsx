import { describe, expect, it } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi, renderApp } from '@/test/renderApp'

const URL = '/api/auth/password-link/tok123'
const anonymous = { 'GET /api/auth/me': { body: { stage: 'ANONYMOUS', user: null, passkeys: false } } }

describe('Choose a password through a link', () => {
  it('saves the password and opens the sign-in with the username', async () => {
    let sent: unknown
    mockApi({
      ...anonymous,
      [`GET ${URL}`]: { body: { username: 'erika', purpose: 'INVITE' } },
      [`POST ${URL}`]: (init?: RequestInit) => {
        sent = JSON.parse(String(init?.body))
        return { status: 204 }
      },
    })
    renderApp('/passwort/tok123')
    const user = userEvent.setup()
    expect(await screen.findByText(/Willkommen bei Logis/)).toHaveTextContent('erika')
    await user.type(screen.getByLabelText('Neues Passwort'), 'mein-eigenes-pw-1')
    await user.type(screen.getByLabelText('Passwort wiederholen'), 'mein-eigenes-pw-2')
    await user.click(screen.getByRole('button', { name: 'Passwort speichern' }))
    expect(await screen.findByText('Die beiden Passwörter stimmen nicht überein.')).toBeInTheDocument()
    expect(sent).toBeUndefined()

    await user.clear(screen.getByLabelText('Passwort wiederholen'))
    await user.type(screen.getByLabelText('Passwort wiederholen'), 'mein-eigenes-pw-1')
    await user.click(screen.getByRole('button', { name: 'Passwort speichern' }))
    await waitFor(() => expect(sent).toEqual({ password: 'mein-eigenes-pw-1' }))
    expect(await screen.findByLabelText('Benutzername')).toHaveValue('erika')
  })

  it('explains an expired or used link', async () => {
    mockApi({ ...anonymous, [`GET ${URL}`]: { status: 410, body: { detail: 'Der Link ist abgelaufen oder wurde schon benutzt.' } } })
    renderApp('/passwort/tok123')
    expect(await screen.findByRole('alert')).toHaveTextContent('Der Link ist abgelaufen oder wurde schon benutzt.')
    expect(screen.queryByLabelText('Neues Passwort')).not.toBeInTheDocument()
  })

  it('shows the username for a forgotten-password link without the welcome', async () => {
    mockApi({ ...anonymous, [`GET ${URL}`]: { body: { username: 'anna', purpose: 'FORGOT' } } })
    renderApp('/passwort/tok123')
    expect(await screen.findByText(/Dein Benutzername/)).toHaveTextContent('anna')
    expect(screen.queryByText(/Willkommen/)).not.toBeInTheDocument()
    expect(screen.getByLabelText('Neues Passwort')).toBeInTheDocument()
  })
})
