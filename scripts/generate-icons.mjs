import { mkdir } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import sharp from 'sharp'

const outDir = new URL('../public/icons/', import.meta.url)
await mkdir(outDir, { recursive: true })
const outPath = fileURLToPath(outDir)

function iconSvg({ maskable = false } = {}) {
  const scale = maskable ? 0.72 : 1
  return `
<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
  <defs>
    <radialGradient id="glow" cx="76%" cy="14%" r="90%">
      <stop offset="0" stop-color="#f2a65a" stop-opacity=".5"/>
      <stop offset=".5" stop-color="#f2a65a" stop-opacity=".08"/>
      <stop offset="1" stop-color="#0a0a0c" stop-opacity="0"/>
    </radialGradient>
    <linearGradient id="sheen" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#ffffff" stop-opacity=".08"/>
      <stop offset="1" stop-color="#ffffff" stop-opacity="0"/>
    </linearGradient>
  </defs>
  <rect width="512" height="512" fill="#0a0a0c"/>
  <rect width="512" height="512" fill="url(#glow)"/>
  <rect width="512" height="512" fill="url(#sheen)"/>
  <g transform="translate(256 256) scale(${scale})">
    <g fill="none" stroke="#f2a65a" stroke-linecap="round">
      <ellipse rx="152" ry="63" transform="rotate(-30)" stroke-width="11"/>
      <ellipse rx="152" ry="63" transform="rotate(32)" stroke-width="11" opacity=".42"/>
      <circle r="46" fill="#f2a65a" stroke="none"/>
      <circle cx="126" cy="-88" r="19" fill="#f2a65a" stroke="none"/>
    </g>
  </g>
</svg>`
}

const targets = [
  ['icon-192.png', 192, false],
  ['icon-512.png', 512, false],
  ['icon-maskable-512.png', 512, true],
  ['apple-touch-icon.png', 180, false],
]

for (const [name, size, maskable] of targets) {
  await sharp(Buffer.from(iconSvg({ maskable }))).resize(size, size).png().toFile(`${outPath}/${name}`)
}

console.log(`Generated ${targets.length} icons in public/icons/`)
