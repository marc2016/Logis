import { request } from '@playwright/test'
import { call, clientIp, signIn, unique } from '../support/api'
import { adminPage, createUser, expect, test } from '../support/fixtures'

type Stage = { stage: string }

/** The first step of a sign-in through the API, from a fresh client. */
async function loginStage(baseURL: string, username: string, password: string) {
  const client = await request.newContext({ baseURL, extraHTTPHeaders: { 'X-Forwarded-For': clientIp() } })
  try {
    await call(client, 'GET', '/api/auth/me')
    return await call<Stage>(client, 'POST', '/api/auth/login', { username, password })
  } catch (e) {
    return { stage: String(e) }
  } finally {
    await client.dispose()
  }
}

test('disable, enable and reset two-factor sign-in of a user', async ({ browser, baseURL }) => {
  const created = await createUser(baseURL!, 'neu')
  const username = created.username
  const admin = await adminPage(browser, baseURL!)
  await admin.goto('/einstellungen/benutzer')
  await expect(admin.getByText(username, { exact: true })).toBeVisible()

  // First sign-in of the new user: two-factor setup.
  const credentials = { username, password: created.password }
  const client = await request.newContext({ baseURL, extraHTTPHeaders: { 'X-Forwarded-For': clientIp() } })
  await signIn(client, credentials)
  await client.dispose()

  const actions = () => admin.getByRole('button', { name: `Aktionen für ${username}` })
  await actions().click()
  await admin.getByRole('menuitem', { name: 'Deaktivieren' }).click()
  await admin.getByRole('dialog').getByRole('button', { name: 'Deaktivieren' }).click()
  // The click only sends the request: wait until it took effect, as for the reset below.
  await expect.poll(async () => (await loginStage(baseURL!, username, credentials.password)).stage).toContain('401')

  await actions().click()
  await admin.getByRole('menuitem', { name: 'Reaktivieren' }).click()
  await admin.getByRole('dialog').getByRole('button', { name: 'Reaktivieren' }).click()
  await expect.poll(async () => (await loginStage(baseURL!, username, credentials.password)).stage).toBe('TOTP_REQUIRED')

  await actions().click()
  await admin.getByRole('menuitem', { name: '2FA zurücksetzen' }).click()
  await admin.getByRole('dialog').getByRole('button', { name: '2FA zurücksetzen' }).click()
  await expect.poll(async () => (await loginStage(baseURL!, username, credentials.password)).stage).toBe('TOTP_ENROLLMENT_REQUIRED')
  await admin.context().close()
})

test('create and archive a category', async ({ browser, baseURL }) => {
  const admin = await adminPage(browser, baseURL!)
  const name = unique('Kategorie ')
  await admin.goto('/einstellungen/kategorien')
  await admin.getByRole('region', { name: 'Ausgaben' }).getByRole('button', { name: 'Hauptkategorie' }).click()
  const dialog = admin.getByRole('dialog', { name: 'Kategorie anlegen (Ausgaben)' })
  await dialog.getByLabel('Name').fill(name)
  await dialog.getByRole('button', { name: 'Speichern' }).click()
  await expect(dialog).toBeHidden()

  await admin.getByRole('button', { name: `${name} archivieren` }).click()
  await expect(admin.getByRole('button', { name: `${name} wiederherstellen` })).toBeVisible()
  await admin.context().close()
})
