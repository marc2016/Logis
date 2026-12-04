import { describe, expect, it } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { authenticated, longTermRentalActive, mockApi, renderApp } from '@/test/renderApp'
import { rentAccount, rentalUnit, tenancy } from './fixtures'

const DOCS = '/api/documents'
const docs = [
  { id: 1, fileName: 'Mietvertrag.pdf', contentType: 'application/pdf', sizeBytes: 2048, createdAt: '2027-01-02T10:00:00Z', category: 'CONTRACT' },
  { id: 2, fileName: 'Zähler.jpg', contentType: 'image/jpeg', sizeBytes: 4096, createdAt: '2027-01-03T10:00:00Z', category: 'HANDOVER' },
  { id: 3, fileName: 'Brief.pdf', contentType: 'application/pdf', sizeBytes: 1024, createdAt: '2027-01-04T10:00:00Z', category: 'OTHER' },
]

function setup(extra: Record<string, unknown> = {}) {
  mockApi({
    'GET /api/auth/me': authenticated(),
    'GET /api/modules': longTermRentalActive,
    'GET /api/preferences': { body: {} },
    'GET /api/longtermrental/units': { body: [rentalUnit()] },
    'GET /api/longtermrental/tenancies': { body: [] },
    'GET /api/longtermrental/tenancies/600': { body: tenancy() },
    'GET /api/longtermrental/tenancies/600/rent-account': { body: rentAccount() },
    [`GET ${DOCS}`]: { body: docs },
    ...(extra as Parameters<typeof mockApi>[0]),
  })
  renderApp('/dauervermietung/mietverhaeltnisse/600')
}

describe('Tenancy documents', () => {
  it('groups documents by category and shows image thumbnails that open in full size', async () => {
    setup()
    const section = await screen.findByRole('region', { name: 'Dokumente' })
    const contracts = await within(section).findByRole('region', { name: 'Mietvertrag' })
    expect(contracts).toHaveTextContent('Mietvertrag.pdf')
    expect(within(section).getByRole('region', { name: 'Sonstiges' })).toHaveTextContent('Brief.pdf')
    expect(within(section).queryByRole('region', { name: 'Schriftverkehr' })).not.toBeInTheDocument()
    const user = userEvent.setup()
    await user.click(within(section).getByRole('button', { name: 'Zähler.jpg ansehen' }))
    const viewer = await screen.findByRole('dialog', { name: 'Zähler.jpg' })
    expect(within(viewer).getByRole('img', { name: 'Zähler.jpg' })).toHaveAttribute('src', '/api/documents/2?inline=true')
  })

  it('opens PDFs in a new tab and keeps the download', async () => {
    setup()
    const section = await screen.findByRole('region', { name: 'Dokumente' })
    const open = await within(section).findByRole('link', { name: 'Mietvertrag.pdf öffnen' })
    expect(open).toHaveAttribute('href', '/api/documents/1?inline=true')
    expect(open).toHaveAttribute('target', '_blank')
    expect(within(section).getByRole('link', { name: 'Mietvertrag.pdf herunterladen' })).toHaveAttribute('href', '/api/documents/1')
    expect(within(section).queryByRole('link', { name: 'Zähler.jpg öffnen' })).not.toBeInTheDocument()
  })

  it('changes the category and uploads with the chosen category', async () => {
    let patched: unknown
    let uploaded: FormData | undefined
    setup({
      'PATCH /api/documents/3': (init?: RequestInit) => {
        patched = JSON.parse(String(init?.body))
        return { body: { ...docs[2], category: 'CORRESPONDENCE' } }
      },
      [`POST ${DOCS}`]: (init?: RequestInit) => {
        uploaded = init?.body as FormData
        return { status: 201, body: docs[0] }
      },
    })
    const user = userEvent.setup()
    const section = await screen.findByRole('region', { name: 'Dokumente' })
    await user.click(await within(section).findByRole('combobox', { name: 'Kategorie von Brief.pdf' }))
    await user.click(await screen.findByRole('option', { name: 'Schriftverkehr' }))
    await waitFor(() => expect(patched).toEqual({ category: 'CORRESPONDENCE' }))

    await user.click(within(section).getByRole('combobox', { name: 'Kategorie für neue Dokumente' }))
    await user.click(await screen.findByRole('option', { name: 'Mietvertrag' }))
    await user.upload(within(section).getByLabelText('Dokument auswählen'), new File(['%PDF'], 'Vertrag.pdf', { type: 'application/pdf' }))
    await waitFor(() => expect(uploaded?.get('category')).toBe('CONTRACT'))
  })
})
