import { expect, openNavigation, test } from '../support/fixtures'

test('a fresh user is signed in and sees the navigation', async ({ page, user }) => {
  await page.goto('/')
  await openNavigation(page)
  await expect(page.getByRole('link', { name: 'Kalender' })).toBeVisible()
  await expect(page.getByRole('button', { name: new RegExp(user.username) })).toBeVisible()
})

test('the app icon is linked, served and shown in the interface', async ({ page, user }) => {
  await page.goto('/')
  await openNavigation(page)
  await expect(page.getByRole('button', { name: new RegExp(user.username) })).toBeVisible()
  const logo = page.getByRole('link', { name: 'Logis', exact: true }).locator('img')
  await expect.poll(() => logo.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0)

  // Unknown paths answer with index.html, so the type tells whether the file exists.
  const links = await page.locator('link[rel="icon"], link[rel="apple-touch-icon"]').evaluateAll((all) => all.map((link) => link.getAttribute('href')!))
  const manifest = await (await page.request.get('/manifest.json')).json()
  const icons = [...links, ...manifest.icons.map((icon: { src: string }) => icon.src)]
  expect(icons).toHaveLength(6)
  for (const icon of icons) {
    expect((await page.request.get(icon)).headers()['content-type'], icon).toMatch(/^image\//)
  }
})
