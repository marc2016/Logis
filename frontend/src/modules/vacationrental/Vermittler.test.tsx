import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { categories } from '@/core/ledger/fixtures'
import type { Agency } from './api'
import { waldeck } from './fixtures'

const vvv: Agency = {
  id: 5,
  name: 'VVV-Stadt- und Citymarketing Talstadt e.V.',
  contactEmail: null,
  archived: false,
  version: 2,
  aliases: [{ id: 50, alias: 'VVV-Stadt- und Citymarketing Talstadt e.V.' }],
  bookingCount: 1,
  editable: true,
}
const holidu: Agency = { id: 6, name: 'Holidu', contactEmail: null, archived: false, version: 0, aliases: [{ id: 60, alias: 'Holidu' }], bookingCount: 3, editable: true }
const holiduDe: Agency = { id: 7, name: 'holidu.de', contactEmail: null, archived: false, version: 0, aliases: [{ id: 70, alias: 'holidu.de' }], bookingCount: 1, editable: true }

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/categories': { body: categories },
  'GET /api/vacationrental/units': { body: [waldeck] },
}

describe('Agencies page', () => {
  it('renames an agency with its version', async () => {
    let body: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/vacationrental/agencies': { body: [vvv, holidu] },
      'PUT /api/vacationrental/agencies/5': (init) => {
        body = JSON.parse(String(init?.body))
        return { body: { ...vvv, name: 'VVV Talstadt' } }
      },
    })
    renderApp('/ferienvermietung/vermittler')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: `${vvv.name} bearbeiten` }))
    const dialog = await screen.findByRole('dialog')
    const name = within(dialog).getByLabelText('Name')
    await user.clear(name)
    await user.type(name, 'VVV Talstadt')
    await user.click(within(dialog).getByRole('button', { name: 'Umbenennen' }))
    await waitFor(() => expect(body).toEqual({ name: 'VVV Talstadt', version: 2 }))
  })

  it('leaves an agency others use to admins', async () => {
    mockApi({ ...base, 'GET /api/vacationrental/agencies': { body: [{ ...holidu, editable: false }] } })
    renderApp('/ferienvermietung/vermittler')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Holidu bearbeiten' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('Dieser Vermittler wird auch von anderen genutzt. Ändern kann ihn nur ein Admin.')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Name')).toBeDisabled()
    expect(within(dialog).getByRole('button', { name: 'Archivieren' })).toBeDisabled()
    expect(within(dialog).getByRole('button', { name: 'Schließen' })).toBeEnabled()
  })

  it('saves, shows and clears the contact address', async () => {
    const bodies: Record<string, unknown>[] = []
    let detail: string | null = null
    mockApi({
      ...base,
      'GET /api/vacationrental/agencies': { body: [{ ...holidu, contactEmail: 'eigentuemer@holidu.example.org' }] },
      'PUT /api/vacationrental/agencies/6/contact': (init) => {
        bodies.push(JSON.parse(String(init?.body)))
        if (detail) return { status: 400, body: { detail } }
        return { body: holidu }
      },
    })
    renderApp('/ferienvermietung/vermittler')
    const user = userEvent.setup()
    expect(await screen.findByRole('cell', { name: 'eigentuemer@holidu.example.org' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Holidu bearbeiten' }))
    const dialog = await screen.findByRole('dialog')
    const field = within(dialog).getByLabelText('Kontaktadresse')
    expect(field).toHaveValue('eigentuemer@holidu.example.org')

    detail = 'Bitte eine gültige E-Mail-Adresse angeben.'
    await user.clear(field)
    await user.type(field, 'holidu at example')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    expect(await within(dialog).findByText('Bitte eine gültige E-Mail-Adresse angeben.')).toBeInTheDocument()

    detail = null
    await user.clear(field)
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(bodies.at(-1)).toEqual({ contactEmail: '', version: 0 }))
    expect(bodies[0]).toEqual({ contactEmail: 'holidu at example', version: 0 })
  })

  it('merges an agency into another one', async () => {
    let merged: Record<string, unknown> | undefined
    mockApi({
      ...base,
      'GET /api/vacationrental/agencies': { body: [holidu, holiduDe] },
      'POST /api/vacationrental/agencies/7/merge': (init) => {
        merged = JSON.parse(String(init?.body))
        return { body: holidu }
      },
    })
    renderApp('/ferienvermietung/vermittler')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'holidu.de bearbeiten' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('combobox', { name: 'Zusammenführen mit' }))
    await user.click(await screen.findByRole('option', { name: 'Holidu' }))
    await user.click(within(dialog).getByRole('button', { name: 'Zusammenführen' }))
    await user.click(within(dialog).getByRole('button', { name: 'Ja' }))
    await waitFor(() => expect(merged).toEqual({ targetId: 6 }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })
})
