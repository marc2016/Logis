import { owner } from '../support/data'
import { expect, test } from '../support/fixtures'
import { call, unique } from '../support/api'
import { waitForMails } from '../support/mail'

/** Two flats with living areas and tenancies, and the allocable costs of the previous year. All values are invented. */
async function house(api: Parameters<typeof call>[0], maxOccupants?: number) {
  const entity = await owner(api)
  const name = unique('Haus Talblick ')
  const property = await call<{ id: number; units: { id: number }[] }>(api, 'POST', '/api/properties', {
    legalEntityId: entity.id,
    name,
    city: 'Talstadt',
    multiUnit: true,
    firstUnit: { name: 'Whg. 1', usage: 'LONG_TERM_RENTAL', livingArea: '60' },
  })
  const withSecond = await call<{ units: { id: number; name: string }[] }>(api, 'POST', `/api/properties/${property.id}/units`, { name: 'Whg. 2', usage: 'LONG_TERM_RENTAL', livingArea: '40' })
  const second = withSecond.units.find((u) => u.name === 'Whg. 2')!
  const rent = { coldRent: '650.00', utilitiesAdvance: '150.00', others: [] }
  const contact = { street: 'Musterweg 1', postalCode: '00000', city: 'Talstadt' }
  const erikaEmail = `${unique('erika.')}@example.org`
  const erika = await call<{ id: number }>(api, 'POST', '/api/longtermrental/tenancies', {
    unitId: property.units[0].id, startDate: '2020-01-01', endDate: null, occupants: 2, tenants: [{ name: 'Erika Musterfrau', email: erikaEmail, ...contact }], rent,
  })
  // Without occupants: the draft names it as missing.
  const max = await call<{ id: number }>(api, 'POST', '/api/longtermrental/tenancies', {
    unitId: second.id, startDate: '2020-01-01', endDate: null, occupants: maxOccupants, tenants: [{ name: 'Max Mustermann', ...contact }], rent,
  })
  const year = new Date().getFullYear() - 1
  await call(api, 'POST', `/api/properties/${property.id}/costs`, { date: `${year}-06-01`, amount: '1000.00', counterparty: 'Stadtkasse', allocation: 'AREA' })
  await call(api, 'POST', `/api/properties/${property.id}/costs`, { date: `${year}-09-01`, amount: '300.00', counterparty: 'Entsorgung Beispiel', allocation: 'OCCUPANTS' })
  return { name, year, erika: erika.id, max: max.id, erikaEmail, propertyId: property.id, units: [property.units[0].id, second.id] }
}

test('a utility statement shares the costs, needs the missing occupants and goes to PDF and rent account', async ({ page, api }) => {
  const h = await house(api)

  await page.goto('/dauervermietung/nebenkosten')
  await page.getByRole('button', { name: 'Abrechnung' }).click()
  const dialog = page.getByRole('dialog', { name: 'Nebenkostenabrechnung' })
  await dialog.getByRole('combobox', { name: 'Objekt' }).click()
  await page.getByRole('option', { name: h.name }).click()
  await dialog.getByRole('button', { name: 'Entwurf anlegen' }).click()
  await expect(page.getByRole('heading', { name: `Nebenkostenabrechnung ${h.year}` })).toBeVisible()

  // Max has no number of occupants yet.
  await expect(page.getByRole('status', { name: 'Fehlende Angaben' })).toContainText('Whg. 2, Max Mustermann: Personenzahl fehlt')
  await expect(page.getByRole('button', { name: 'Abrechnen' })).toBeDisabled()
  const statementUrl = page.url()

  await page.getByRole('table', { name: 'Ergebnisse' }).getByRole('link', { name: 'Max Mustermann' }).click()
  await page.getByRole('button', { name: 'Bearbeiten' }).click()
  const edit = page.getByRole('dialog')
  await edit.getByLabel('Personen im Haushalt').fill('1')
  await edit.getByRole('button', { name: 'Speichern' }).click()
  await expect(edit).toBeHidden()

  // By area 600,00 / 400,00 and by occupants 200,00 / 100,00, against 1.800,00 advances each.
  await page.goto(statementUrl)
  const results = page.getByRole('table', { name: 'Ergebnisse' })
  await expect(results.getByRole('row', { name: /Erika Musterfrau/ })).toContainText('Guthaben 1.000,00 €')
  await expect(results.getByRole('row', { name: /Max Mustermann/ })).toContainText('Guthaben 1.300,00 €')
  await page.getByRole('button', { name: 'Abrechnen' }).click()
  await page.getByRole('button', { name: 'Ja' }).click()
  await expect(page.getByText(/abgerechnet am/)).toBeVisible()
  await expect(page.getByRole('link', { name: 'PDF für Erika Musterfrau' })).toBeVisible()

  // „Alle senden“: Erika gets the PDF by mail; Max has no address (change utility-statement-mail).
  await page.getByRole('button', { name: 'Alle senden' }).click()
  await page.getByRole('button', { name: 'Ja' }).click()
  await expect(page.getByRole('status', { name: 'Hinweise zum Versand' })).toContainText('Max Mustermann: keine E-Mail-Adresse')
  await expect(results.getByRole('row', { name: /Erika Musterfrau/ })).toContainText(`gesendet am`)
  const [mail] = await waitForMails(h.erikaEmail, 1)
  expect(mail).toContain(`Subject: Nebenkostenabrechnung ${h.year}`)
  expect(mail).toContain('application/pdf')
  expect(mail).toContain('Guthaben')

  // The tenancy has the PDF and the credit in its rent account.
  await page.goto(`/dauervermietung/mietverhaeltnisse/${h.erika}`)
  await expect(page.getByRole('region', { name: 'Dokumente' })).toContainText(`Nebenkostenabrechnung ${h.year}.pdf`)
  const entries = page.getByRole('region', { name: 'Mietkonto' }).getByRole('table', { name: 'Abrechnungen' })
  await expect(entries.getByRole('row', { name: new RegExp(`Nebenkosten ${h.year}`) })).toContainText('Guthaben 1.000,00 €')
})

test('hot water by consumption: meter readings decide the share beyond the base share by area', async ({ page, api }) => {
  const h = await house(api, 1)
  // 1.000,00 hot water, 30 % by area (60/40 m²), 70 % by consumption: 30 m³ and 10 m³ (change consumption-costs).
  await call(api, 'POST', `/api/properties/${h.propertyId}/costs`, { date: `${h.year}-12-01`, amount: '1000.00', counterparty: 'Warmwasser Beispiel', allocation: 'CONSUMPTION', meterKind: 'HOT_WATER', baseShare: 30 })
  for (const [unitId, start, end] of [[h.units[0], '100', '130'], [h.units[1], '50', '60']] as const) {
    const meter = await call<{ id: number }>(api, 'POST', `/api/properties/${h.propertyId}/meters`, { unitId, kind: 'HOT_WATER', number: `WW-${unitId}`, measure: 'CUBIC_METRES' })
    await call(api, 'POST', `/api/meters/${meter.id}/readings`, { date: `${h.year}-01-01`, value: start })
    await call(api, 'POST', `/api/meters/${meter.id}/readings`, { date: `${h.year}-12-31`, value: end })
  }
  const statement = await call<{ id: number }>(api, 'POST', '/api/longtermrental/utility-statements', { propertyId: h.propertyId })

  await page.goto(`/dauervermietung/nebenkosten/${statement.id}`)
  const costs = page.getByRole('table', { name: 'Kosten' })
  const water = costs.getByRole('row', { name: /Warmwasser Beispiel/ })
  await expect(water).toContainText('nach Verbrauch Warmwasser (30 % nach Wohnfläche)')
  await expect(water).toContainText('705,00 €')
  await expect(water).toContainText('295,00 €')
  await expect(page.getByRole('status', { name: 'Fehlende Angaben' })).toHaveCount(0)
  // 600 + 200 + 705 = 1.505,00 against 1.800,00 advances.
  await expect(page.getByRole('table', { name: 'Ergebnisse' }).getByRole('row', { name: /Erika Musterfrau/ })).toContainText('Guthaben 295,00 €')
})
