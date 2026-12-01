import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, mockApi, renderApp, vacationRentalActive } from '@/test/renderApp'
import { waldeck } from './fixtures'

const URL = '/api/vacationrental/units/70/owner-labels/manage'
const labels = [
  { id: 1, name: 'Familie A', ownerUses: 3, nights: 14 },
  { id: 2, name: 'familie a.', ownerUses: 1, nights: 4 },
  { id: 3, name: 'Test', ownerUses: 1, nights: 1 },
]

const base = {
  'GET /api/auth/me': authenticated(),
  'GET /api/modules': vacationRentalActive,
  'GET /api/vacationrental/units': { body: [waldeck] },
}

describe('Owner-use labels', () => {
  it('lists the labels with owner uses and nights', async () => {
    mockApi({ ...base, [`GET ${URL}`]: { body: { labels, canEdit: true } } })
    renderApp('/ferienvermietung/labels')
    const table = await screen.findByRole('table', { name: 'Labels' })
    expect(within(table).getByRole('row', { name: /Familie A 3 14/ })).toBeInTheDocument()
  })

  it('renames and shows the message for an existing name', async () => {
    const sent: unknown[] = []
    mockApi({
      ...base,
      [`GET ${URL}`]: { body: { labels, canEdit: true } },
      [`PUT ${URL}/2`]: (init?: RequestInit) => {
        sent.push(JSON.parse(String(init?.body)))
        return sent.length === 1
          ? { status: 409, body: { detail: 'Dieses Label gibt es schon. Bitte zusammenführen.' } }
          : { body: { labels, canEdit: true } }
      },
    })
    renderApp('/ferienvermietung/labels')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'familie a. umbenennen' }))
    const dialog = await screen.findByRole('dialog', { name: 'Label umbenennen' })
    await user.clear(within(dialog).getByLabelText('Name'))
    await user.type(within(dialog).getByLabelText('Name'), 'Familie A')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    expect(await within(dialog).findByText('Dieses Label gibt es schon. Bitte zusammenführen.')).toBeInTheDocument()
    await user.clear(within(dialog).getByLabelText('Name'))
    await user.type(within(dialog).getByLabelText('Name'), 'Familie A (Kinder)')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(sent[1]).toEqual({ name: 'Familie A (Kinder)' }))
  })

  it('merges into another label and deletes after confirming', async () => {
    let merged: unknown
    let deleted = false
    mockApi({
      ...base,
      [`GET ${URL}`]: { body: { labels, canEdit: true } },
      [`POST ${URL}/2/merge`]: (init?: RequestInit) => {
        merged = JSON.parse(String(init?.body))
        return { body: { labels, canEdit: true } }
      },
      [`DELETE ${URL}/3`]: () => {
        deleted = true
        return { body: { labels, canEdit: true } }
      },
    })
    renderApp('/ferienvermietung/labels')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'familie a. zusammenführen' }))
    const dialog = await screen.findByRole('dialog', { name: 'Labels zusammenführen' })
    await user.click(within(dialog).getByRole('combobox', { name: 'Zusammenführen mit' }))
    await user.click(await screen.findByRole('option', { name: 'Familie A' }))
    await user.click(within(dialog).getByRole('button', { name: 'Zusammenführen' }))
    await waitFor(() => expect(merged).toEqual({ targetId: 1 }))

    await user.click(screen.getByRole('button', { name: 'Test löschen' }))
    expect(screen.getByText('Test von 1 Eigenbelegung entfernen?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Ja' }))
    await waitFor(() => expect(deleted).toBe(true))
  })

  it('shows viewers the labels without actions', async () => {
    mockApi({ ...base, [`GET ${URL}`]: { body: { labels, canEdit: false } } })
    renderApp('/ferienvermietung/labels')
    await screen.findByRole('table', { name: 'Labels' })
    expect(screen.queryByRole('button', { name: /umbenennen/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /löschen/ })).not.toBeInTheDocument()
  })
})
