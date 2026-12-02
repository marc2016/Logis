import { expect, test } from '../support/fixtures'
import { adminPage } from '../support/fixtures'
import { unique } from '../support/api'
import { passwordToken } from '../support/mail'

test('an admin invites a user, who chooses a password through the mail and starts the two-factor setup', async ({ browser, baseURL }) => {
  const admin = await adminPage(browser, baseURL!)
  const username = unique('einl.')
  const email = `${username}@example.org`
  await admin.goto('/einstellungen/benutzer')
  await admin.getByRole('button', { name: 'Benutzer einladen' }).click()
  const dialog = admin.getByRole('dialog', { name: 'Benutzer einladen' })
  await dialog.getByLabel('Benutzername').fill(username)
  await dialog.getByLabel('Anzeigename').fill('Erika Musterfrau')
  await dialog.getByLabel('E-Mail-Adresse').fill(email)
  await dialog.getByRole('button', { name: 'Einladen' }).click()
  await expect(dialog).toBeHidden()
  await expect(admin.getByText(`Einladung an ${email} gesendet.`)).toBeVisible()
  const row = admin.getByRole('row', { name: new RegExp(username) })
  await expect(row).toContainText('Einladung offen')

  // The invited person opens the link from the mail in their own browser.
  const token = await passwordToken(email)
  const context = await browser.newContext({ baseURL })
  const page = await context.newPage()
  await page.goto(`/passwort/${token}`)
  await expect(page.getByText(/Willkommen bei Logis/)).toContainText(username)
  const password = `Mein-${username}-2026`
  await page.getByLabel('Neues Passwort').fill(password)
  await page.getByLabel('Passwort wiederholen').fill(password)
  await page.getByRole('button', { name: 'Passwort speichern' }).click()

  // The sign-in page has the username; after the password the two-factor setup follows.
  await expect(page).toHaveURL(/\/login/)
  await expect(page.getByLabel('Benutzername')).toHaveValue(username)
  await page.getByLabel('Passwort').fill(password)
  await page.getByRole('button', { name: 'Weiter' }).click()
  await expect(page.getByText('Zwei-Faktor-Anmeldung einrichten')).toBeVisible()

  // The link works only once, and the invitation is no longer open.
  await page.goto(`/passwort/${token}`)
  await expect(page.getByRole('alert')).toContainText('Der Link ist abgelaufen oder wurde schon benutzt.')
  await admin.reload()
  await expect(admin.getByRole('row', { name: new RegExp(username) })).not.toContainText('Einladung offen')
  await context.close()
  await admin.context().close()
})
