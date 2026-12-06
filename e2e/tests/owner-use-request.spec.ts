import { call, unique } from '../support/api'
import { holidayHome, inDays } from '../support/data'
import { expect, test } from '../support/fixtures'

const dayName = new Intl.DateTimeFormat('de-DE', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' })
const monthName = new Intl.DateTimeFormat('de-DE', { month: 'long', year: 'numeric', timeZone: 'UTC' })

/** The calendar cell of an ISO day, within its month row. */
function cell(page: import('@playwright/test').Page, iso: string) {
  const date = new Date(`${iso}T00:00:00Z`)
  return page.getByRole('row', { name: monthName.format(date), exact: true }).getByRole('gridcell', { name: dayName.format(date) })
}

function german(iso: string) {
  const [y, m, d] = iso.split('-')
  return `${d}.${m}.${y}`
}

test('pick an owner use in the calendar and copy the mail to the managing agency', async ({ page, api, context }) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write'])
  const home = await holidayHome(api)
  const agencyName = unique('Ferienbüro ')
  const agency = await call<{ id: number }>(api, 'POST', '/api/vacationrental/agencies', { name: agencyName })
  // An earlier owner use was blocked through this agency, which makes it the managing agency of the unit.
  await call(api, 'POST', '/api/vacationrental/bookings', { unitId: home.unitId, arrival: inDays(20), departure: inDays(22), kind: 'OWNER', agencyId: agency.id })

  // The agency gets a contact address.
  await page.goto('/ferienvermietung/vermittler')
  await page.getByRole('button', { name: `${agencyName} bearbeiten` }).click()
  const edit = page.getByRole('dialog', { name: 'Vermittler bearbeiten' })
  await edit.getByLabel('Kontaktadresse').fill('eigentuemer@ferienbuero.example.org')
  await edit.getByRole('button', { name: 'Speichern' }).click()
  await expect(page.getByText('Kontaktadresse gespeichert.')).toBeVisible()
  await edit.getByRole('button', { name: 'Schließen' }).first().click()
  await expect(page.getByRole('row', { name: new RegExp(agencyName) })).toContainText('eigentuemer@ferienbuero.example.org')

  // Two taps in the calendar: arrival, then departure.
  const arrival = inDays(60)
  const departure = inDays(64)
  await page.goto(`/ferienvermietung/kalender?year=${arrival.slice(0, 4)}`)
  await expect(page.getByRole('combobox', { name: 'Einheit' })).toContainText(home.name)
  await cell(page, arrival).click()
  await expect(page.getByText('Abreisetag wählen')).toBeVisible()
  await cell(page, departure).click()

  const dialog = page.getByRole('dialog', { name: 'Eigenbelegung eintragen' })
  await expect(dialog).toContainText(`${german(arrival)} – ${german(departure)}`)
  await expect(dialog.getByLabel('Vermittler')).toContainText(agencyName)
  await dialog.getByRole('button', { name: 'Speichern' }).click()

  // The mail to the managing agency, ready to copy.
  const mail = page.getByRole('region', { name: 'Mail an Verwalter' })
  await expect(mail).toContainText(`${agencyName} <eigentuemer@ferienbuero.example.org>`)
  await expect(mail.getByLabel('Betreff')).toHaveValue(`Eigentümerblockung ${home.name}: ${german(arrival)} – ${german(departure)}`)
  await expect(mail.getByLabel('Text')).toHaveValue(new RegExp(`vom ${german(arrival)} bis ${german(departure)} \\(4 Nächte\\)`))
  await mail.getByRole('button', { name: 'Text kopieren' }).click()
  await expect(page.getByText('Text kopiert.')).toBeVisible()
  expect(await page.evaluate(() => navigator.clipboard.readText())).toContain(`vom ${german(arrival)} bis ${german(departure)}`)
  await expect(mail.getByRole('link', { name: 'Im Mailprogramm öffnen' })).toHaveAttribute('href', /^mailto:eigentuemer@ferienbuero\.example\.org\?subject=/)

  // The calendar shows the new owner use.
  await page.getByRole('button', { name: 'Schließen' }).click()
  await expect(page.getByRole('row', { name: monthName.format(new Date(`${arrival}T00:00:00Z`)), exact: true }).getByRole('button', { name: 'Eigenbelegung' })).toBeVisible()
})
