import { inDays, longTermUnit, tenancy } from '../support/data'
import { expect, test } from '../support/fixtures'
import { connectMailbox, deliver, fetchMails } from '../support/mail'

/** A valid 1×1 PNG, so the browser draws the embedded image. */
const PIXEL_BASE64 = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=='
const PDF = '%PDF-1.4\n% e2e test file\n'

/** An invented tenant's mail with an HTML body, an embedded logo, a remote image and a PDF attachment. */
function tenantMail(subject: string) {
  const boundary = 'mixed-boundary'
  const related = 'related-boundary'
  return [
    'From: Erika Musterfrau <erika.musterfrau@example.org>',
    'To: verwaltung@example.org',
    `Subject: ${subject}`,
    `Message-ID: <${Date.now()}.${Math.random()}@example.org>`,
    'MIME-Version: 1.0',
    `Content-Type: multipart/mixed; boundary="${boundary}"`,
    '',
    `--${boundary}`,
    `Content-Type: multipart/related; boundary="${related}"`,
    '',
    `--${related}`,
    'Content-Type: text/html; charset=UTF-8',
    '',
    '<p>Sehr geehrte Damen und Herren,</p><table><tr><td>Wohnung</td><td>Whg. 1</td></tr></table>',
    '<img src="cid:logo@example.org" alt="Logo"><img src="https://tracker.example.org/pixel.png" alt="Pixel">',
    '<script>document.title = "gehackt"</script>',
    `--${related}`,
    'Content-Type: image/png',
    'Content-ID: <logo@example.org>',
    'Content-Disposition: inline; filename="logo.png"',
    'Content-Transfer-Encoding: base64',
    '',
    PIXEL_BASE64,
    `--${related}--`,
    `--${boundary}`,
    'Content-Type: application/pdf',
    'Content-Disposition: attachment; filename="Kuendigung.pdf"',
    '',
    PDF,
    `--${boundary}--`,
    '',
  ].join('\r\n')
}

test('open a PDF in a new tab, read an uploaded mail with its attachment and the original of an inbox mail', async ({ page, api, user }) => {
  const unit = await longTermUnit(api)
  const lease = await tenancy(api, unit.unitId, inDays(-90), 'Erika Musterfrau')
  await page.goto(`/dauervermietung/mietverhaeltnisse/${lease.id}`)
  const documents = page.getByRole('region', { name: 'Dokumente' })

  // A PDF opens inline in a new tab; downloading stays possible.
  await documents.getByLabel('Dokument auswählen').setInputFiles({ name: 'Mietvertrag.pdf', mimeType: 'application/pdf', buffer: Buffer.from(PDF) })
  const open = documents.getByRole('link', { name: 'Mietvertrag.pdf öffnen' })
  await expect(open).toHaveAttribute('target', '_blank')
  await expect(documents.getByRole('link', { name: 'Mietvertrag.pdf herunterladen' })).toBeVisible()
  const pdf = await page.request.get((await open.getAttribute('href'))!)
  expect(pdf.headers()['content-type']).toBe('application/pdf')
  expect(pdf.headers()['content-disposition']).toContain('inline')
  // The new tab may not have navigated yet when it opens: wait for its request instead of reading its address.
  const [tab, request] = await Promise.all([
    page.context().waitForEvent('page'),
    page.context().waitForEvent('request', (r) => r.url().includes('/api/documents/') && r.url().includes('inline=true')),
    open.click(),
  ])
  expect(request.frame().page()).toBe(tab)
  await tab.close()

  // A mail uploaded as a document opens in the mail view.
  await documents.getByRole('combobox', { name: 'Kategorie für neue Dokumente' }).click()
  await page.getByRole('option', { name: 'Schriftverkehr' }).click()
  await documents.getByLabel('Dokument auswählen').setInputFiles({ name: 'Kuendigung.eml', mimeType: 'message/rfc822', buffer: Buffer.from(tenantMail('Kündigung zum Monatsende')) })
  await expect(documents.getByRole('region', { name: 'Schriftverkehr' })).toContainText('Kuendigung.eml')
  await documents.getByRole('button', { name: 'Kuendigung.eml öffnen' }).click()
  const view = page.getByRole('dialog', { name: 'Kündigung zum Monatsende' })
  await expect(view).toContainText('Erika Musterfrau <erika.musterfrau@example.org>')
  const body = view.frameLocator('iframe[title="Mailinhalt"]')
  await expect(body.getByText('Sehr geehrte Damen und Herren,')).toBeVisible()
  await expect(body.getByRole('cell', { name: 'Whg. 1' })).toBeVisible()
  // The embedded logo is drawn, the remote image has no source, and the script did not run.
  await expect.poll(() => body.getByRole('img', { name: 'Logo' }).evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(1)
  await expect(body.getByRole('img', { name: 'Pixel' })).not.toHaveAttribute('src', /.+/)
  await expect(body.locator('script')).toHaveCount(0)

  const attachment = view.getByRole('region', { name: 'Anhänge' }).getByRole('link', { name: /Kuendigung\.pdf/ })
  await expect(attachment).toHaveAttribute('target', '_blank')
  const file = await page.request.get((await attachment.getAttribute('href'))!)
  expect(file.headers()['content-type']).toBe('application/pdf')
  expect(file.headers()['content-disposition']).toContain('inline')
  await page.keyboard.press('Escape')

  // The original of an inbox mail.
  const address = `${user.username}@example.org`
  await connectMailbox(api, address)
  await deliver(address, tenantMail('Frage zur Nebenkostenabrechnung'))
  await fetchMails(api, /Frage zur Nebenkostenabrechnung/, 1)
  await page.goto('/posteingang')
  await page.getByRole('row', { name: /Frage zur Nebenkostenabrechnung/ }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Original öffnen' }).click()
  // The inbox dialog carries the same subject; the mail view is the one with the download.
  const original = page.getByRole('dialog').filter({ has: page.getByRole('link', { name: 'Als .eml herunterladen' }) })
  await expect(original.frameLocator('iframe[title="Mailinhalt"]').getByText('Sehr geehrte Damen und Herren,')).toBeVisible()
  await expect(original.getByRole('region', { name: 'Anhänge' })).toContainText('Kuendigung.pdf')
  await expect(original.getByRole('link', { name: 'Als .eml herunterladen' })).toHaveAttribute('href', /\/original\.eml$/)
})
