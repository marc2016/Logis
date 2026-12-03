import { call, unique } from '../support/api'
import { germanDate, owner } from '../support/data'
import { expect, test } from '../support/fixtures'

test('a meter of a flat with two readings shows the consumption and rejects a lower value', async ({ page, api }) => {
  const entity = await owner(api)
  const name = unique('Haus ')
  const property = await call<{ id: number }>(api, 'POST', '/api/properties', {
    legalEntityId: entity.id, name, city: 'Talstadt', multiUnit: true, firstUnit: { name: 'Whg. 1', usage: 'LONG_TERM_RENTAL' },
  })

  await page.goto(`/immobilien/${property.id}`)
  const section = page.getByRole('region', { name: 'Zähler' })
  await section.getByRole('button', { name: 'Zähler', exact: true }).click()
  const dialog = page.getByRole('dialog', { name: 'Zähler anlegen' })
  await dialog.getByRole('combobox', { name: 'Wo' }).click()
  await page.getByRole('option', { name: 'Whg. 1' }).click()
  await dialog.getByLabel('Zählernummer').fill('WW-1001')
  await dialog.getByRole('button', { name: 'Speichern' }).click()
  await expect(dialog).toBeHidden()

  const record = async (date: string, value: string) => {
    await section.getByRole('button', { name: 'Ablesung erfassen' }).click()
    const reading = page.getByRole('dialog', { name: 'Ablesung erfassen' })
    await reading.getByRole('textbox', { name: 'Datum' }).fill(germanDate(date))
    await reading.getByLabel(/Zählerstand/).fill(value)
    await reading.getByRole('button', { name: 'Speichern' }).click()
    return reading
  }
  await expect(await record('2027-01-01', '12,5')).toBeHidden()
  await expect(await record('2027-12-31', '48,25')).toBeHidden()
  const meters = section.getByRole('list', { name: 'Zähler Whg. 1' })
  await expect(meters).toContainText('48,25 m³ am 31.12.2027 · Verbrauch 35,75 m³')

  const rejected = await record('2028-01-31', '10')
  await expect(rejected.getByText('Der Zählerstand passt nicht zu den Ablesungen davor und danach.')).toBeVisible()
  await rejected.getByRole('button', { name: 'Abbrechen' }).click()

  await meters.getByRole('button', { name: 'Verlauf zeigen: WW-1001' }).click()
  await expect(meters.getByRole('list', { name: 'Ablesungen WW-1001' })).toContainText('01.01.2027')
})
