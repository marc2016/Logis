import { readFileSync } from 'node:fs'
import { expect, test } from '../support/fixtures'
import { booking, holidayHome } from '../support/data'
import { connectMailbox, deliver, fetchMails, serviceInvoice } from '../support/mail'

/** Built from invented positions by the backend's ServiceInvoicePdfs (checked by ServiceInvoiceReaderTest). */
const PDF = readFileSync(new URL('../fixtures/service-invoice.pdf', import.meta.url))

test('a service invoice from a mail becomes costs of the unit and of its booking', async ({ page, api, user }) => {
  const home = await holidayHome(api)
  // The PDF names the stays 05.10.–08.10.2026 (with booking) and 27.10.–03.11.2026 (without).
  await booking(api, home.unitId, '2026-10-05', '2026-10-08', 'Erika Musterfrau')
  const address = `${user.username}@example.org`
  await connectMailbox(api, address)
  await deliver(address, serviceInvoice({ to: address, subject: 'Rechnung Nr. E2E-4711', pdf: PDF, fileName: 'Rechnung E2E-4711.pdf' }))
  await fetchMails(api, /Rechnung Nr\. E2E-4711/, 1)

  await page.goto('/posteingang')
  const mailRow = page.getByRole('row', { name: /Rechnung Nr\. E2E-4711/ })
  await expect(mailRow.getByRole('cell', { name: 'Rechnung erfasst' })).toBeVisible()
  await mailRow.click()
  await page.getByRole('dialog').getByRole('button', { name: 'Zur Rechnung' }).click()

  // The first invoice of the provider asks for the unit.
  await expect(page.getByRole('heading', { name: 'Hausservice Beispiel · Rechnung E2E-4711' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Bestätigen' })).toBeDisabled()
  await page.getByRole('combobox', { name: 'Einheit' }).click()
  await page.getByRole('option', { name: home.name }).click()
  await expect(page.getByRole('status', { name: 'Abgleich mit Buchungen' })).toContainText('27.10.2026 – 03.11.2026: kein Aufenthalt in Logis')
  await expect(page.getByRole('table', { name: 'Aufenthalte' }).getByRole('link', { name: 'Erika Musterfrau' })).toBeVisible()

  const others = page.getByRole('table', { name: 'Weitere Positionen' })
  // Keywords suggest a category for every position; the user changes them.
  await expect(others.getByText('Vorschlag', { exact: true })).toHaveCount(3)
  await expect(others.getByRole('row', { name: /Hecke/ }).getByRole('combobox')).toHaveText('Nebenkosten')
  for (const [position, category] of [['Hausbetreuung', 'Gebühren'], ['Mülltonnen', 'Gebühren'], ['Hecke', 'Sonstige Ausgaben']]) {
    await others.getByRole('row', { name: new RegExp(position) }).getByRole('combobox').click()
    await page.getByRole('option', { name: category, exact: true }).click()
  }
  await expect(others.getByText('Vorschlag', { exact: true })).toHaveCount(0)
  await page.getByRole('button', { name: 'Bestätigen' }).click()
  await expect(page.getByText('4 Kosten der Einheit angelegt, zusammen 487,19 €.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Wieder öffnen' })).toBeVisible()

  // The booking shows its cleaning: 112,90 € net, 134,35 € gross plus the rounding cent.
  await page.getByRole('table', { name: 'Aufenthalte' }).getByRole('link', { name: 'Erika Musterfrau' }).click()
  const costs = page.getByRole('region', { name: 'Kosten' })
  await expect(costs).toContainText('Hausservice Beispiel · Rechnung E2E-4711')
  await expect(costs).toContainText('134,36 €')

  // The costs are in the finances of the property.
  await page.goto(`/immobilien/${home.propertyId}`)
  await expect(page.getByRole('region', { name: 'Finanzen' }).getByRole('row', { name: /Hausservice Beispiel/ })).toHaveCount(4)
})
