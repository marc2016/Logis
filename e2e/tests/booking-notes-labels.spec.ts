import { expect, test } from '../support/fixtures'
import { booking, germanDate, holidayHome, inDays } from '../support/data'
import { call } from '../support/api'

test('an owner use gets labels that are offered again and shown in the calendar, and a booking gets a note', async ({ page, api }) => {
  const home = await holidayHome(api)
  const arrival = inDays(40)
  const departure = inDays(45)
  const [y, m] = arrival.split('-').map(Number)
  const monthName = new Intl.DateTimeFormat('de-DE', { month: 'long', year: 'numeric' }).format(new Date(y, m - 1, 1))

  // An owner use with two labels, recorded in the dialog.
  await page.goto(`/ferienvermietung/kalender?year=${y}`)
  await expect(page.getByRole('combobox', { name: 'Einheit' })).toContainText(home.name)
  await page.getByRole('button', { name: 'Buchung' }).click()
  const dialog = page.getByRole('dialog', { name: 'Buchung erfassen' })
  await dialog.getByRole('radio', { name: 'Eigenbelegung' }).click()
  await dialog.getByRole('textbox', { name: 'Anreise' }).fill(germanDate(arrival))
  await dialog.getByRole('textbox', { name: 'Abreise' }).fill(germanDate(departure))
  await dialog.getByLabel('Wer war da?').fill('Familie A')
  await dialog.getByLabel('Wer war da?').press('Enter')
  await dialog.getByLabel('Wer war da?').fill('Freunde B')
  await dialog.getByRole('button', { name: 'Label hinzufügen' }).click()
  await dialog.getByLabel('Notiz').fill('Heizung prüfen')
  await dialog.getByRole('button', { name: 'Speichern' }).click()
  await expect(dialog).toBeHidden()

  // The calendar bar names who was there.
  const bar = page.getByRole('row', { name: monthName }).getByRole('button', { name: 'Eigenbelegung · Familie A, Freunde B' })
  await expect(bar).toBeVisible()

  // The next owner use on the unit offers the labels.
  const next = await call<{ id: number }>(api, 'POST', '/api/vacationrental/bookings', {
    unitId: home.unitId, arrival: inDays(60), departure: inDays(62), kind: 'OWNER',
  })
  await page.goto(`/ferienvermietung/buchungen/${next.id}`)
  const known = page.getByLabel('Bekannte Labels')
  await known.getByRole('button', { name: 'Familie A' }).click()
  await page.getByRole('button', { name: 'Speichern' }).click()
  await expect(page.getByText('Buchung gespeichert.')).toBeVisible()
  await page.reload()
  await expect(page.getByRole('list', { name: 'Gewählte Labels' })).toContainText('Familie A')

  // A note on a guest booking stays after reloading.
  const stay = await booking(api, home.unitId, inDays(70), inDays(72), 'Erika Musterfrau')
  await page.goto(`/ferienvermietung/buchungen/${stay.id}`)
  await expect(page.getByLabel('Wer war da?')).toHaveCount(0)
  await page.getByLabel('Notiz').fill('Anreise erst gegen 20 Uhr')
  await page.getByRole('button', { name: 'Speichern' }).click()
  await expect(page.getByText('Buchung gespeichert.')).toBeVisible()
  await page.reload()
  await expect(page.getByLabel('Notiz')).toHaveValue('Anreise erst gegen 20 Uhr')
})
