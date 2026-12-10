#!/usr/bin/env node
// Paints the neck strap texture shared by every transmitter tier (textures/entity/transmitter_strap.png, 16x16).
// The renderer draws the strap as bands and small boxes and samples four columns of 4 texels:
//   u 0..4   webbing: from the snap hooks to the chest, twill weave with stitched selvedges
//   u 4..8   neck pad: over the shoulders and across the back, with the X stitching of the reference photo
//   u 8..12  steel: lugs and snap hooks
//   u 12..16 black plastic: the slide buckles
// Run from the repository root: node blockbench/transmitter-strap.mjs
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const W = 16, H = 16;
const d = Buffer.alloc(W * H * 4);
const set = (x, y, hex) => { const n = parseInt(hex.slice(1), 16); const i = (y * W + x) * 4; d[i] = n >> 16 & 255; d[i + 1] = n >> 8 & 255; d[i + 2] = n & 255; d[i + 3] = 255; };

for (let y = 0; y < H; y++) {
  // webbing: selvedges with a stitch every other row, a 2-texel twill in between with a brass tracer thread
  for (let x = 0; x < 4; x++) {
    let c;
    if (x === 0 || x === 3) c = y % 4 === 1 ? '#6A6A70' : '#3E3E43';
    else c = (x + y) % 3 === 0 ? '#2F2F33' : (x + y) % 3 === 1 ? '#232326' : '#1B1B1E';
    if (x === 2 && y % 8 < 3) c = '#8A6A2C';
    set(x, y, c);
  }
  // neck pad: padded, with lighter piping and an X stitch every 8 rows
  for (let x = 4; x < 8; x++) {
    const i = x - 4, j = y % 8;
    let c = i === 0 || i === 3 ? '#46464B' : '#26262A';
    if (j === i * 2 || j === 7 - i * 2) c = '#6E6E74';
    if (j === 0 && (i === 1 || i === 2)) c = '#1A1A1D';
    set(x, y, c);
  }
  // steel: polished, with a highlight and a dark edge
  for (let x = 8; x < 12; x++) set(x, y, x === 9 ? '#E6EAF0' : x === 11 ? '#6C727B' : x === 8 ? '#9AA1AB' : '#B9BFC8');
  // plastic: matte black with a soft rim
  for (let x = 12; x < 16; x++) set(x, y, x === 12 || x === 15 ? '#3A3A3E' : (y % 4 === 2 ? '#1A1A1C' : '#242427'));
}

const CRC = (() => { const t = new Uint32Array(256); for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; } return t; })();
const crc32 = b => { let c = 0xffffffff; for (const x of b) c = CRC[(c ^ x) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (type, data) => { const l = Buffer.alloc(4); l.writeUInt32BE(data.length); const t = Buffer.from(type); const c = Buffer.alloc(4); c.writeUInt32BE(crc32(Buffer.concat([t, data]))); return Buffer.concat([l, t, data, c]); };
const raw = Buffer.alloc((W * 4 + 1) * H);
for (let y = 0; y < H; y++) d.copy(raw, y * (W * 4 + 1) + 1, y * W * 4, (y + 1) * W * 4);
const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(H, 4); ihdr[8] = 8; ihdr[9] = 6;
const out = path.join(process.cwd(), 'src', 'main', 'resources', 'assets', 'create_rc', 'textures', 'entity', 'transmitter_strap.png');
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.writeFileSync(out, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
console.log('Wrote', path.relative(process.cwd(), out));
