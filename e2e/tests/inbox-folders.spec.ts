import { expect, test } from '../support/fixtures'
import { connectMailbox, deliver, moveMailsTo } from '../support/mail'

test('tick a subfolder of the mail account and fetch its mails', async ({ page, api, user }) => {
  const address = `${user.username}@example.org`
  const ref = String(Date.now()).slice(-6)
  const mail = (name: string) =>
    `From: news@example.org\nTo: ${address}\nSubject: ${name} ${ref}\nMessage-ID: <${name}-${ref}@example.org>\n\nHallo`
  await deliver(address, mail('Unterordner'))
  await moveMailsTo(address, 'Buchungen.Holidu')
  await deliver(address, mail('Posteingang'))
  await connectMailbox(api, address)

  await page.goto('/posteingang')
  await page.getByRole('button', { name: 'Einstellungen', exact: true }).click()
  const folders = page.getByRole('group', { name: 'Ordner' })
  await expect(folders.getByRole('checkbox')).toHaveCount(1)
  await expect(folders.getByRole('checkbox', { name: 'INBOX' })).toBeChecked()
  await folders.getByRole('button', { name: 'Ordner laden' }).click()
  const subfolder = folders.getByRole('checkbox', { name: 'Buchungen.Holidu' })
  await expect(subfolder).not.toBeChecked()
  await subfolder.click()
  await page.getByRole('button', { name: 'Speichern' }).click()
  await expect(page.getByText('Postfach gespeichert und erreichbar.')).toBeVisible()

  await page.getByRole('button', { name: 'Jetzt abrufen' }).click()
  await expect(page.getByRole('row', { name: `Mail Unterordner ${ref}` })).toBeVisible({ timeout: 30_000 })
  await expect(page.getByRole('row', { name: `Mail Posteingang ${ref}` })).toBeVisible()

  // The choice is shown again without loading the list.
  await page.reload()
  await page.getByRole('button', { name: 'Einstellungen', exact: true }).click()
  await expect(folders.getByRole('checkbox', { name: 'INBOX' })).toBeChecked()
  await expect(subfolder).toBeChecked()
})
