import { expect, secondUser, test } from '../support/fixtures'
import { connectMailbox, deliver, fetchMails } from '../support/mail'

test('share one of two mailboxes, work with its mail as an editor, then only read', async ({ page, api, user, browser, baseURL }) => {
  const ref = String(Date.now()).slice(-6)
  const agency = `${user.username}@example.org`
  const invoices = `rechnungen.${user.username}@example.org`
  const mail = (to: string, name: string) =>
    `From: news@example.org\nTo: ${to}\nSubject: ${name} ${ref}\nMessage-ID: <${name}-${ref}@example.org>\n\nHallo`
  await connectMailbox(api, agency)
  await connectMailbox(api, invoices, undefined, 'Rechnungen')
  await deliver(agency, mail(agency, 'Vertraulich'))
  await deliver(invoices, mail(invoices, 'Rundbrief'))
  await fetchMails(api, new RegExp(ref), 2)
  const other = await secondUser(browser, baseURL!, 'mitleser')

  // The owner sees the mails of both and shares only one mailbox.
  await page.goto('/posteingang')
  const newsletter = page.getByRole('row', { name: `Mail Rundbrief ${ref}` })
  await expect(newsletter).toBeVisible()
  await expect(page.getByRole('row', { name: `Mail Vertraulich ${ref}` })).toBeVisible()
  const mailbox = page.getByRole('listitem', { name: 'Postfach Rechnungen' })
  await mailbox.getByRole('button', { name: 'Freigaben' }).click()
  const sharing = page.getByRole('dialog', { name: 'Freigaben: Rechnungen' })
  await sharing.getByRole('combobox', { name: 'Rolle für Einladung' }).click()
  await expect(page.getByRole('option')).toHaveText(['Lesen', 'Bearbeiten'])
  await page.getByRole('option', { name: 'Bearbeiten' }).click()
  await sharing.getByRole('combobox', { name: 'Benutzer einladen' }).click()
  await page.getByPlaceholder('Name oder Benutzername').fill(other.user.username)
  await page.getByRole('option', { name: new RegExp(other.user.username) }).click()
  await sharing.getByRole('button', { name: 'Einladen' }).click()
  const role = sharing.getByRole('combobox', { name: `Rolle von ${other.user.displayName}` })
  await expect(role).toHaveText('Bearbeiten')

  // The other user sees that mailbox only, without its settings, and ignores the mail.
  const theirs = other.page
  await theirs.goto('/posteingang')
  const shared = theirs.getByRole('listitem', { name: 'Postfach Rechnungen' })
  await expect(shared.getByRole('button', { name: 'Jetzt abrufen' })).toBeVisible()
  await expect(shared.getByRole('button', { name: 'Einstellungen' })).toBeHidden()
  await expect(theirs.getByRole('row', { name: `Mail Vertraulich ${ref}` })).toBeHidden()
  const theirMail = theirs.getByRole('row', { name: `Mail Rundbrief ${ref}` })
  await theirMail.click()
  await theirs.getByRole('dialog').getByRole('button', { name: 'Ignorieren' }).click()
  await expect(theirMail.getByRole('cell', { name: 'Ignoriert' })).toBeVisible()

  // The owner sees the result and lowers the role: the other user can only read from then on.
  await role.click()
  await page.getByRole('option', { name: 'Lesen' }).click()
  await expect(role).toHaveText('Lesen')
  await page.keyboard.press('Escape')
  await page.reload()
  await expect(newsletter.getByRole('cell', { name: 'Ignoriert' })).toBeVisible()
  await theirs.reload()
  await expect(shared.getByText('Lesen', { exact: true })).toBeVisible()
  await expect(shared.getByRole('button', { name: 'Jetzt abrufen' })).toBeHidden()
  await theirMail.click()
  const dialog = theirs.getByRole('dialog')
  await expect(dialog.getByRole('button', { name: 'Original öffnen' })).toBeVisible()
  await expect(dialog.getByRole('button', { name: 'Löschen' })).toBeHidden()
  await theirs.context().close()
})
