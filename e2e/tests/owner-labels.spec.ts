import { expect, test } from '../support/fixtures'
import { holidayHome, inDays } from '../support/data'
import { call } from '../support/api'

test('two spellings of a label are renamed and merged, and the calendar shows the merged label', async ({ page, api }) => {
  const home = await holidayHome(api)
  const ownerUse = (arrival: string, departure: string, labels: string[]) =>
    call(api, 'POST', '/api/vacationrental/bookings', { unitId: home.unitId, arrival, departure, kind: 'OWNER', labels })
  const arrival = inDays(40)
  await ownerUse(arrival, inDays(44), ['Familie A'])
  await ownerUse(inDays(50), inDays(52), ['Familie A.'])
  await ownerUse(inDays(60), inDays(61), ['Fam. A'])

  await page.goto(`/ferienvermietung/labels?unitId=${home.unitId}`)
  const table = page.getByRole('table', { name: 'Labels' })
  await expect(table.getByRole('row')).toHaveCount(4)

  // Renaming onto an existing name asks to merge instead.
  await page.getByRole('button', { name: 'Familie A. umbenennen' }).click()
  const rename = page.getByRole('dialog', { name: 'Label umbenennen' })
  await rename.getByLabel('Name').fill('familie a')
  await rename.getByRole('button', { name: 'Speichern' }).click()
  await expect(rename.getByText('Dieses Label gibt es schon. Bitte zusammenführen.')).toBeVisible()
  await rename.getByRole('button', { name: 'Abbrechen' }).click()

  for (const name of ['Familie A.', 'Fam. A']) {
    await page.getByRole('button', { name: `${name} zusammenführen` }).click()
    const merge = page.getByRole('dialog', { name: 'Labels zusammenführen' })
    await merge.getByRole('combobox', { name: 'Zusammenführen mit' }).click()
    await page.getByRole('option', { name: 'Familie A', exact: true }).click()
    await merge.getByRole('button', { name: 'Zusammenführen' }).click()
    await expect(merge).toBeHidden()
  }
  await expect(table.getByRole('row')).toHaveCount(2)
  await expect(table.getByRole('row', { name: /Familie A/ })).toContainText('3')

  // The calendar shows the merged name on the owner use of the former spelling.
  const [y, m] = inDays(50).split('-').map(Number)
  const monthName = new Intl.DateTimeFormat('de-DE', { month: 'long', year: 'numeric' }).format(new Date(y, m - 1, 1))
  await page.goto(`/ferienvermietung/kalender?year=${y}`)
  await expect(page.getByRole('combobox', { name: 'Einheit' })).toContainText(home.name)
  await expect(page.getByRole('row', { name: monthName }).getByRole('button', { name: 'Eigenbelegung · Familie A' }).first()).toBeVisible()
})
