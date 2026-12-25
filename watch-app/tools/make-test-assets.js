/**
 * Generate test PNGs for Spike G0 (no external libraries: just zlib + a hand-written PNG encoder).
 * - src/common/logo.png                  : 192x192 icon
 * - src/common/arrow.png                 : 72x72 navigation arrow
 * - src/common/tiles/t_<col>_<row>.png    : 3x3 "map" tiles 256x256 (RGBA) with a blue route running through them
 * - src/common/tile_pal.png               : one 8-bit palette tile (smaller, to test whether the watch supports it)
 * - src/common/sample-tile.js            : that palette tile as base64, used for the write/read-file test
 *
 * Run: node tools/make-test-assets.js
 */
const fs = require('fs')
const path = require('path')
const zlib = require('zlib')

const OUT = path.join(__dirname, '..', 'src', 'common')

// ---------- PNG encoder ----------
const CRC_TABLE = (() => {
  const t = new Uint32Array(256)
  for (let n = 0; n < 256; n++) {
    let c = n
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    t[n] = c >>> 0
  }
  return t
})()
function crc32(buf) {
  let c = 0xffffffff
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length)
  const td = Buffer.concat([Buffer.from(type, 'ascii'), data])
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td))
  return Buffer.concat([len, td, crc])
}
function encodeRGBA(w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h)
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0
    rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4)
  }
  const ihdr = Buffer.alloc(13)
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4)
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0)),
  ])
}
/** 8-bit palette PNG (colour type 3): much smaller than RGBA for maps with few colours. */
function encodePalette(w, h, rgba) {
  const palette = []
  const index = new Map()
  const idx = Buffer.alloc(w * h)
  for (let i = 0; i < w * h; i++) {
    const key = (rgba[i * 4] << 16) | (rgba[i * 4 + 1] << 8) | rgba[i * 4 + 2]
    let p = index.get(key)
    if (p === undefined) {
      if (palette.length >= 256) throw new Error('too many colours')
      p = palette.length; palette.push(key); index.set(key, p)
    }
    idx[i] = p
  }
  const raw = Buffer.alloc((w + 1) * h)
  for (let y = 0; y < h; y++) { raw[y * (w + 1)] = 0; idx.copy(raw, y * (w + 1) + 1, y * w, (y + 1) * w) }
  const plte = Buffer.alloc(palette.length * 3)
  palette.forEach((c, i) => { plte[i * 3] = c >> 16; plte[i * 3 + 1] = (c >> 8) & 0xff; plte[i * 3 + 2] = c & 0xff })
  const ihdr = Buffer.alloc(13)
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4)
  ihdr[8] = 8; ihdr[9] = 3; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr), chunk('PLTE', plte), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0)),
  ])
}

// ---------- Simple raster (no anti-aliasing: few colours -> small palette PNGs) ----------
function canvas(w, h, bg) {
  const px = Buffer.alloc(w * h * 4)
  for (let i = 0; i < w * h; i++) { px[i * 4] = bg[0]; px[i * 4 + 1] = bg[1]; px[i * 4 + 2] = bg[2]; px[i * 4 + 3] = bg[3] ?? 255 }
  const set = (x, y, c) => {
    if (x < 0 || y < 0 || x >= w || y >= h) return
    const i = (y * w + x) * 4
    px[i] = c[0]; px[i + 1] = c[1]; px[i + 2] = c[2]; px[i + 3] = c[3] ?? 255
  }
  /** Thick line segment (in coordinates that may lie outside the canvas). */
  const line = (x1, y1, x2, y2, width, c) => {
    const r = width / 2
    const minX = Math.floor(Math.min(x1, x2) - r), maxX = Math.ceil(Math.max(x1, x2) + r)
    const minY = Math.floor(Math.min(y1, y2) - r), maxY = Math.ceil(Math.max(y1, y2) + r)
    const dx = x2 - x1, dy = y2 - y1, len2 = dx * dx + dy * dy
    for (let y = Math.max(0, minY); y <= Math.min(h - 1, maxY); y++) {
      for (let x = Math.max(0, minX); x <= Math.min(w - 1, maxX); x++) {
        let t = len2 === 0 ? 0 : ((x - x1) * dx + (y - y1) * dy) / len2
        t = Math.max(0, Math.min(1, t))
        const cx = x1 + t * dx - x, cy = y1 + t * dy - y
        if (cx * cx + cy * cy <= r * r) set(x, y, c)
      }
    }
  }
  const polygon = (pts, c) => {
    const ys = pts.map(p => p[1])
    for (let y = Math.max(0, Math.floor(Math.min(...ys))); y <= Math.min(h - 1, Math.ceil(Math.max(...ys))); y++) {
      const xs = []
      for (let i = 0; i < pts.length; i++) {
        const [ax, ay] = pts[i], [bx, by] = pts[(i + 1) % pts.length]
        if ((ay <= y && by > y) || (by <= y && ay > y)) xs.push(ax + (y - ay) / (by - ay) * (bx - ax))
      }
      xs.sort((a, b) => a - b)
      for (let k = 0; k + 1 < xs.length; k += 2) for (let x = Math.ceil(xs[k]); x <= Math.floor(xs[k + 1]); x++) set(x, y, c)
    }
  }
  return { px, set, line, polygon, w, h }
}

const BG = [242, 239, 233]
const CASING = [210, 205, 196]
const ROAD = [255, 255, 255]
const MAJOR = [252, 214, 164]
const BLUE = [26, 115, 232]
const BLUE_DARK = [11, 71, 161]
const PARK = [200, 230, 201]
const TILE = 256
const WORLD = TILE * 3

// "World" 768x768 split into 9 tiles. Roads + route are drawn in world coordinates.
const roads = [
  { pts: [[0, 140], [768, 160]], w: 22, c: MAJOR },
  { pts: [[0, 470], [768, 430]], w: 16, c: ROAD },
  { pts: [[200, 0], [230, 768]], w: 16, c: ROAD },
  { pts: [[520, 0], [500, 768]], w: 22, c: MAJOR },
  { pts: [[0, 700], [400, 600], [768, 650]], w: 12, c: ROAD },
  { pts: [[350, 0], [380, 300], [600, 320]], w: 10, c: ROAD },
]
const route = [[215, 768], [222, 460], [500, 440], [510, 150], [768, 158]]

function drawWorldInto(cv, offX, offY) {
  cv.polygon([[600 - offX, 520 - offY], [740 - offX, 540 - offY], [720 - offX, 640 - offY], [610 - offX, 620 - offY]], PARK)
  for (const r of roads) for (let i = 0; i + 1 < r.pts.length; i++)
    cv.line(r.pts[i][0] - offX, r.pts[i][1] - offY, r.pts[i + 1][0] - offX, r.pts[i + 1][1] - offY, r.w + 4, CASING)
  for (const r of roads) for (let i = 0; i + 1 < r.pts.length; i++)
    cv.line(r.pts[i][0] - offX, r.pts[i][1] - offY, r.pts[i + 1][0] - offX, r.pts[i + 1][1] - offY, r.w, r.c)
  for (let i = 0; i + 1 < route.length; i++)
    cv.line(route[i][0] - offX, route[i][1] - offY, route[i + 1][0] - offX, route[i + 1][1] - offY, 14, BLUE_DARK)
  for (let i = 0; i + 1 < route.length; i++)
    cv.line(route[i][0] - offX, route[i][1] - offY, route[i + 1][0] - offX, route[i + 1][1] - offY, 9, BLUE)
}

function main() {
  fs.mkdirSync(path.join(OUT, 'tiles'), { recursive: true })
  let totalRgba = 0, totalPal = 0
  for (let row = 0; row < 3; row++) {
    for (let col = 0; col < 3; col++) {
      const cv = canvas(TILE, TILE, BG)
      drawWorldInto(cv, col * TILE, row * TILE)
      // Tile number marker in the corner (col+row*3+1 dots), to tell tiles apart on screen
      for (let k = 0; k <= col + row * 3; k++) cv.line(8 + k * 10, 8, 8 + k * 10, 8, 6, [120, 120, 120])
      const rgba = encodeRGBA(TILE, TILE, cv.px)
      const pal = encodePalette(TILE, TILE, cv.px)
      totalRgba += rgba.length; totalPal += pal.length
      fs.writeFileSync(path.join(OUT, 'tiles', `t_${col}_${row}.png`), rgba)
      if (col === 1 && row === 1) {
        fs.writeFileSync(path.join(OUT, 'tile_pal.png'), pal)
        fs.writeFileSync(
          path.join(OUT, 'sample-tile.js'),
          `// Auto-generated by tools/make-test-assets.js: 8-bit palette PNG tile ${pal.length} bytes\n` +
          `export default '${pal.toString('base64')}'\n`,
        )
      }
    }
  }

  // Arrow 72x72, transparent background
  const a = canvas(72, 72, [0, 0, 0, 0])
  a.polygon([[36, 4], [64, 64], [36, 50], [8, 64]], [255, 255, 255, 255])
  a.polygon([[36, 10], [59, 59], [36, 46], [13, 59]], BLUE)
  fs.writeFileSync(path.join(OUT, 'arrow.png'), encodeRGBA(72, 72, a.px))

  // Icon 192x192
  const ic = canvas(192, 192, BLUE)
  ic.polygon([[96, 30], [150, 160], [96, 130], [42, 160]], [255, 255, 255])
  fs.writeFileSync(path.join(OUT, 'logo.png'), encodeRGBA(192, 192, ic.px))

  console.log(`9 RGBA tiles: ${totalRgba} bytes (avg ${Math.round(totalRgba / 9)}); 9 palette tiles: ${totalPal} bytes (avg ${Math.round(totalPal / 9)})`)
}

main()
