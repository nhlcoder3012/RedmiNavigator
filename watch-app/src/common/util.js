// Small utilities (Vela JS is not guaranteed to have atob/TextEncoder).

const B64 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'
const LOOKUP = (() => {
  const t = new Uint8Array(256).fill(255)
  for (let i = 0; i < B64.length; i++) t[B64.charCodeAt(i)] = i
  return t
})()

/** Decode base64 -> Uint8Array. */
export function base64ToBytes(s) {
  const clean = s.replace(/[^A-Za-z0-9+/]/g, '')
  const out = new Uint8Array(Math.floor(clean.length * 3 / 4))
  let o = 0
  for (let i = 0; i + 1 < clean.length; i += 4) {
    const a = LOOKUP[clean.charCodeAt(i)]
    const b = LOOKUP[clean.charCodeAt(i + 1)]
    const c = i + 2 < clean.length ? LOOKUP[clean.charCodeAt(i + 2)] : 64
    const d = i + 3 < clean.length ? LOOKUP[clean.charCodeAt(i + 3)] : 64
    out[o++] = (a << 2) | (b >> 4)
    if (c !== 64 && o < out.length) out[o++] = ((b & 15) << 4) | (c >> 2)
    if (d !== 64 && o < out.length) out[o++] = ((c & 3) << 6) | d
  }
  return out.subarray(0, o)
}

/** Byte length of a UTF-8 string (to measure bandwidth). */
export function utf8Length(s) {
  let n = 0
  for (let i = 0; i < s.length; i++) {
    const c = s.charCodeAt(i)
    if (c < 0x80) n += 1
    else if (c < 0x800) n += 2
    else if (c >= 0xd800 && c <= 0xdbff) { n += 4; i++ }
    else n += 3
  }
  return n
}

export function now() {
  return Date.now()
}
