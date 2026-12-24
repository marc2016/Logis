// Renders every app icon from public/favicon.svg. Run `npm run icons` after changing that file and commit the result.
import { readFile, writeFile } from 'node:fs/promises'
import sharp from 'sharp'

const publicDir = new URL('../public/', import.meta.url)
const svg = await readFile(new URL('favicon.svg', publicDir))

// The first rect is the tile. Its color fills the corners of icons that the system crops itself.
const background = /<rect\b[^>]*\bfill="(#[0-9a-f]{3,6})"/i.exec(svg.toString())?.[1]
if (!background) throw new Error('favicon.svg needs a <rect> with a hex fill as its tile')

/** The icon as PNG; `fullBleed` without transparent corners, for systems that apply their own mask. */
function render(size, { fullBleed = false } = {}) {
  const image = sharp(svg, { density: (72 * size) / 64 }).resize(size, size)
  return (fullBleed ? image.flatten({ background }) : image).png().toBuffer()
}

/** An ICO file that holds the given PNGs. */
function ico(entries) {
  const header = Buffer.alloc(6 + 16 * entries.length)
  header.writeUInt16LE(1, 2)
  header.writeUInt16LE(entries.length, 4)
  let offset = header.length
  entries.forEach(({ size, png }, index) => {
    const at = 6 + 16 * index
    header.writeUInt8(size, at)
    header.writeUInt8(size, at + 1)
    header.writeUInt16LE(1, at + 4)
    header.writeUInt16LE(32, at + 6)
    header.writeUInt32LE(png.length, at + 8)
    header.writeUInt32LE(offset, at + 12)
    offset += png.length
  })
  return Buffer.concat([header, ...entries.map(({ png }) => png)])
}

const files = {
  'favicon.ico': ico(await Promise.all([16, 32, 48].map(async (size) => ({ size, png: await render(size) })))),
  'apple-touch-icon.png': await render(180, { fullBleed: true }),
  'icon-192.png': await render(192),
  'icon-512.png': await render(512),
  'icon-maskable-512.png': await render(512, { fullBleed: true }),
  // Not used by the app: the admin uploads it to the Pushover application (see README).
  'icon-pushover-72.png': await render(72),
}
for (const [name, content] of Object.entries(files)) {
  await writeFile(new URL(name, publicDir), content)
  console.log(`${name}: ${content.length} bytes`)
}
