import { clientIp } from '../support/api'
import { createUser, expect, test } from '../support/fixtures'
import { passwordToken } from '../support/mail'
import { freshTotp } from '../support/totp'
import { signIn } from '../support/api'

test('a user requests a link for a forgotten password, chooses a new one and still needs the second factor', async ({ browser, baseURL }) => {
  // Two sign-ins wait for fresh TOTP time steps of 30 seconds each.
  test.slow()
  const user = await createUser(baseURL!, 'vergessen')
  const setup = await browser.newContext({ baseURL, extraHTTPHeaders: { 'X-Forwarded-For': clientIp() } })
  await signIn(setup.request, user)
  await setup.close()

  const context = await browser.newContext({ baseURL, extraHTTPHeaders: { 'X-Forwarded-For': clientIp() } })
  const page = await context.newPage()
  await page.goto('/login')
  await page.getByRole('button', { name: 'Passwort vergessen?' }).click()
  await page.getByLabel('Benutzername oder E-Mail-Adresse').fill(user.email)
  await page.getByRole('button', { name: 'Link anfordern' }).click()
  await expect(page.getByRole('status')).toContainText('Falls es dieses Konto gibt, haben wir eine E-Mail mit einem Link geschickt.')

  // The second mail to the address: the first was the invitation.
  const token = await passwordToken(user.email, 2)
  await page.goto(`/passwort/${token}`)
  await expect(page.getByText(/Dein Benutzername/)).toContainText(user.username)
  const password = `Neu-${user.username}-2026`
  await page.getByLabel('Neues Passwort').fill(password)
  await page.getByLabel('Passwort wiederholen').fill(password)
  await page.getByRole('button', { name: 'Passwort speichern' }).click()

  await expect(page.getByLabel('Benutzername')).toHaveValue(user.username)
  await page.getByLabel('Passwort', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Weiter' }).click()
  await page.getByLabel('Code aus der Authenticator-App').fill(await freshTotp(user.secret!))
  await page.getByRole('button', { name: 'Anmelden' }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await context.close()
})
