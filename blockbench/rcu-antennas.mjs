#!/usr/bin/env node
// Generates the RCU antenna models (phase 10), the GPS compass, and their item sprites. Run from the repository root:
//
//   node blockbench/rcu-antennas.mjs
//
// Writes, for each tier N of 1..4 (copper whip, brass telescopic, dish, aether mast):
//   blockbench/remote-control-unit/rcu_antenna_t<N>.bbmodel   editable source (one texture, the cubes below)
//   textures/block/rcu_antenna_t<N>.png                       64x64 texture, one region per cube face
//   models/block/rcu_antenna_t<N>.json                        the antenna, drawn by RcuAntennaRenderer on the RCU
//   models/block/rcu_antenna_t<N>_led.json                    its status LED, drawn full bright while it blinks
//   models/block/rcu_antenna_t4_ring.json                     (tier 4) a floating ring, drawn spinning three times
//   textures/item/<item>.png                                  16x16 sprites of the four antenna items
//   blockbench/remote-control-unit/rcu_gps.bbmodel           the GPS compass (case and needle), editable source
//   textures/block/rcu_gps.png                                its texture; the dial is drawn four texels per pixel
//   models/block/rcu_gps.json                                 the case, a blockstate part of the RCU (gps=true)
//   models/block/rcu_gps_needle.json                          the needle, turned towards north by RcuAntennaRenderer
//   textures/item/gps_module.png                              the GPS module's sprite
//
// The antennas stand on the RCU's status dome (6..10 x 12..14 x 6..10). They follow the tier mark of
// DESIGN-CONTROLE D4: one pin of copper for tier 1, two of brass for tier 2, three of rose quartz for tier 3 and
// four aether pins for tier 4, along the front edge of the collar. Textures are shaded procedurally per material.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import crypto from 'node:crypto';

const ROOT = process.cwd();
const ASSETS = path.join(ROOT, 'src', 'main', 'resources', 'assets', 'create_rc');
const BB_DIR = path.join(ROOT, 'blockbench', 'remote-control-unit');
const ATLAS = 64;

// ---------------------------------------------------------------- png
const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    t[n] = c >>> 0;
  }
  return t;
})();
const crc32 = buf => {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
};
const chunk = (type, data) => {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crc]);
};
const png = (w, h, rgba) => {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
};
const rgb = hex => [parseInt(hex.slice(1, 3), 16), parseInt(hex.slice(3, 5), 16), parseInt(hex.slice(5, 7), 16), 255];
const write = (file, content) => {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
};
const json = value => JSON.stringify(value, null, 2) + '\n';

// ---------------------------------------------------------------- materials
// Four shades each, dark to highlight, from the mod's palette (generate-assets.mjs BLOCK_PALETTE) plus the rose
// quartz of DESIGN-CONTROLE D4 and the aether tones of tier 4.
const MATERIALS = {
  graphite: ['#2B2B2B', '#353535', '#3B3B3C', '#464647'],
  andesite: ['#505351', '#686C68', '#828784', '#9AA49D'],
  copper: ['#6B3422', '#9A5038', '#C87456', '#E3826C'],
  brass: ['#724731', '#9E6947', '#BF8E55', '#F7CB6C'],
  cream: ['#949188', '#D4C2A4', '#EEE4CE', '#F9F2DE'],
  quartz: ['#A9566F', '#C97A92', '#E8A6B8', '#F5C9D3'],
  aetherDark: ['#1C1530', '#2A1F45', '#3A2C5C', '#4D3B78'],
  aether: ['#5F9FA8', '#86D4D6', '#B5F2EC', '#E6FFFB'],
  aetherGlow: ['#7B4FD0', '#9C6CF0', '#C29BFF', '#EAD9FF'],
  led: ['#AE0000', '#CD0000', '#FD0000', '#FF6A5A'],
  screen: ['#13161D', '#171B23', '#20232A', '#5371C6']
};

/** The colour of pixel (u, v) of a w x h face of a cube of {@code material}, lit from above. */
const shade = (material, face, u, v, w, h) => {
  const ramp = MATERIALS[material];
  let level;
  if (face === 'up') level = 3;
  else if (face === 'down') level = 0;
  else {
    // Vertical faces: lighter at the top, darker at the bottom; north/east slightly brighter than south/west.
    const t = h <= 1 ? 0.5 : v / (h - 1);
    level = t < 0.34 ? 2 : t < 0.75 ? 1 : 1;
    if ((face === 'north' || face === 'east') && level < 3 && h > 2 && v === 0) level = 3;
  }
  // A one texel darker rim on faces big enough to show it.
  const rim = w >= 4 && h >= 3 && (u === 0 || u === w - 1 || v === h - 1);
  if (rim) level = Math.max(0, level - 1);
  // Banding on long thin parts (masts): every fourth texel a step darker, like section joints.
  if (w <= 2 && h >= 6 && face !== 'up' && face !== 'down' && v % 4 === 3) level = Math.max(0, level - 1);
  return rgb(ramp[level]);
};

// ---------------------------------------------------------------- tiers
const box = (name, material, from, to, extra = {}) => ({ name, material, from, to, ...extra });
const pins = (count, material) => {
  const out = [];
  const step = 1;
  const start = 8 - (count * step) / 2 + 0.25;
  for (let i = 0; i < count; i++) {
    const x = start + i * step;
    out.push(box(`pin_${i + 1}`, material, [x, 15, 9.25], [x + 0.5, 15.75, 9.75]));
  }
  return out;
};
const collar = material => box('collar', material, [6, 14, 6], [10, 15, 10]);
const led = () => box('led', 'led', [7.5, 14.25, 10], [8.5, 14.75, 10.25]);

const DISH_TILT = { rotation: { angle: -22.5, axis: 'x', origin: [8, 22, 8] } };

const TIERS = [
  {
    tier: 1,
    item: 'copper_antenna',
    parts: [
      collar('graphite'),
      box('base', 'copper', [7, 15, 7], [9, 17, 9]),
      box('mast', 'copper', [7.5, 17, 7.5], [8.5, 27, 8.5]),
      box('tip', 'brass', [7.25, 27, 7.25], [8.75, 28.5, 8.75]),
      ...pins(1, 'copper')
    ]
  },
  {
    tier: 2,
    item: 'brass_antenna',
    parts: [
      collar('graphite'),
      box('sleeve', 'brass', [7, 15, 7], [9, 19, 9]),
      box('section_1', 'graphite', [7.5, 19, 7.5], [8.5, 23, 8.5]),
      box('section_2', 'andesite', [7.5, 23, 7.5], [8.5, 27, 8.5]),
      box('section_3', 'graphite', [7.75, 27, 7.75], [8.25, 30, 8.25]),
      box('tip', 'brass', [7.5, 30, 7.5], [8.5, 31, 8.5]),
      box('dipole', 'brass', [5, 24, 7.75], [11, 24.5, 8.25]),
      ...pins(2, 'brass')
    ]
  },
  {
    tier: 3,
    item: 'dish_antenna',
    parts: [
      collar('quartz'),
      box('mast', 'graphite', [7, 15, 7], [9, 20, 9]),
      box('yoke', 'brass', [6, 20, 7], [10, 21, 9]),
      box('yoke_west', 'brass', [6, 21, 7.5], [6.5, 23, 8.5]),
      box('yoke_east', 'brass', [9.5, 21, 7.5], [10, 23, 8.5]),
      box('dish_back', 'graphite', [5, 23, 8], [11, 29, 9], DISH_TILT),
      box('dish_face', 'cream', [4.5, 22.5, 7], [11.5, 29.5, 8], DISH_TILT),
      box('rim_west', 'quartz', [3.5, 22.5, 6], [4.5, 29.5, 7.5], DISH_TILT),
      box('rim_east', 'quartz', [11.5, 22.5, 6], [12.5, 29.5, 7.5], DISH_TILT),
      box('rim_top', 'quartz', [4.5, 29.5, 6], [11.5, 30.5, 7.5], DISH_TILT),
      box('rim_bottom', 'quartz', [4.5, 21.5, 6], [11.5, 22.5, 7.5], DISH_TILT),
      box('feed_arm', 'brass', [7.75, 25.75, 3], [8.25, 26.25, 7], DISH_TILT),
      box('feed_horn', 'copper', [7.5, 25.5, 2], [8.5, 26.5, 3], DISH_TILT),
      ...pins(3, 'quartz')
    ]
  },
  {
    tier: 4,
    item: 'aether_antenna',
    parts: [
      collar('aetherDark'),
      box('base', 'aetherDark', [7, 15, 7], [9, 17, 9]),
      box('fin_north', 'aetherGlow', [7.75, 15, 5.5], [8.25, 18, 7]),
      box('fin_south', 'aetherGlow', [7.75, 15, 9], [8.25, 18, 10.5]),
      box('fin_west', 'aetherGlow', [5.5, 15, 7.75], [7, 18, 8.25]),
      box('fin_east', 'aetherGlow', [9, 15, 7.75], [10.5, 18, 8.25]),
      box('mast', 'aether', [7.5, 17, 7.5], [8.5, 29, 8.5]),
      box('crystal', 'aetherGlow', [7, 29, 7], [9, 31, 9], { rotation: { angle: 45, axis: 'y', origin: [8, 30, 8] } }),
      ...pins(4, 'aetherGlow')
    ],
    ring: [
      box('ring_north', 'aetherGlow', [5.5, 0, 5.5], [10.5, 0.5, 6.5]),
      box('ring_south', 'aetherGlow', [5.5, 0, 9.5], [10.5, 0.5, 10.5]),
      box('ring_west', 'aetherGlow', [5.5, 0, 6.5], [6.5, 0.5, 9.5]),
      box('ring_east', 'aetherGlow', [9.5, 0, 6.5], [10.5, 0.5, 9.5])
    ]
  }
];

// ---------------------------------------------------------------- atlas
const FACES = ['north', 'east', 'south', 'west', 'up', 'down'];

/** Face size in texels, rounded up so half texels still get a whole pixel. */
const faceSize = (el, face) => {
  const [x1, y1, z1] = el.from;
  const [x2, y2, z2] = el.to;
  // A part may draw finer than one texel per pixel (the GPS dial).
  const k = el.density || 1;
  const size = d => Math.max(1, Math.ceil(d * k - 1e-6));
  const dx = size(x2 - x1), dy = size(y2 - y1), dz = size(z2 - z1);
  return face === 'north' || face === 'south' ? [dx, dy] : face === 'east' || face === 'west' ? [dz, dy] : [dx, dz];
};

const packAtlas = elements => {
  const slots = [];
  for (const el of elements) for (const face of FACES) {
    const [w, h] = faceSize(el, face);
    slots.push({ el, face, w, h });
  }
  slots.sort((a, b) => (b.h - a.h) || (b.w - a.w));
  const regions = new Map();
  let x = 0, y = 0, shelf = 0;
  for (const s of slots) {
    if (x + s.w > ATLAS) { x = 0; y += shelf; shelf = 0; }
    if (y + s.h > ATLAS) throw new Error(`atlas overflow at ${s.el.name}.${s.face}`);
    regions.set(`${s.el.name}.${s.face}`, { px: x, py: y, w: s.w, h: s.h });
    x += s.w;
    shelf = Math.max(shelf, s.h);
  }
  const rgba = Buffer.alloc(ATLAS * ATLAS * 4);
  for (const s of slots) {
    const r = regions.get(`${s.el.name}.${s.face}`);
    for (let v = 0; v < r.h; v++) for (let u = 0; u < r.w; u++) {
      const paint = s.el.paint && s.el.paint[s.face];
      const c = paint ? rgb(paint(u, v, r.w, r.h)) : shade(s.el.material, s.face, u, v, r.w, r.h);
      const i = ((r.py + v) * ATLAS + r.px + u) * 4;
      rgba[i] = c[0]; rgba[i + 1] = c[1]; rgba[i + 2] = c[2]; rgba[i + 3] = c[3];
    }
  }
  return { regions, png: png(ATLAS, ATLAS, rgba) };
};

const modelJson = (elements, regions, texture) => json({
  texture_size: [ATLAS, ATLAS],
  textures: { 0: texture, particle: texture },
  elements: elements.map(el => {
    const faces = {};
    for (const face of FACES) {
      const r = regions.get(`${el.name}.${face}`);
      const s = 16 / ATLAS;
      faces[face] = { uv: [r.px * s, r.py * s, (r.px + r.w) * s, (r.py + r.h) * s], texture: '#0' };
    }
    const out = { name: el.name, from: el.from, to: el.to };
    if (el.rotation) out.rotation = el.rotation;
    out.faces = faces;
    return out;
  })
});

const bbModel = (name, elements, regions, pngBuffer) => {
  const outliner = [];
  const bbElements = elements.map(el => {
    const uuid = crypto.randomUUID();
    outliner.push(uuid);
    const faces = {};
    for (const face of FACES) {
      const r = regions.get(`${el.name}.${face}`);
      faces[face] = { uv: [r.px, r.py, r.px + r.w, r.py + r.h], texture: 0 };
    }
    return {
      name: el.name, box_uv: false, rescale: false, locked: false, from: el.from, to: el.to, autouv: 0, color: 0,
      origin: el.rotation ? el.rotation.origin : [8, 8, 8],
      rotation: el.rotation ? ['x', 'y', 'z'].map(a => a === el.rotation.axis ? el.rotation.angle : 0) : [0, 0, 0],
      faces, type: 'cube', uuid
    };
  });
  return json({
    meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
    name, model_identifier: name, visible_box: [1, 1, 0], resolution: { width: ATLAS, height: ATLAS },
    elements: bbElements, outliner,
    textures: [{
      path: `${name}.png`, name: `${name}.png`, folder: 'block', namespace: 'create_rc', id: '0', particle: true,
      render_mode: 'default', render_sides: 'auto', visible: true, internal: true, saved: true,
      uuid: crypto.randomUUID(), source: `data:image/png;base64,${pngBuffer.toString('base64')}`
    }]
  });
};

for (const t of TIERS) {
  const id = `rcu_antenna_t${t.tier}`;
  const all = [...t.parts, led(), ...(t.ring || [])];
  const { regions, png: texture } = packAtlas(all);
  const textureId = `create_rc:block/${id}`;
  write(path.join(ASSETS, 'textures/block', `${id}.png`), texture);
  write(path.join(ASSETS, 'models/block', `${id}.json`), modelJson(t.parts, regions, textureId));
  write(path.join(ASSETS, 'models/block', `${id}_led.json`), modelJson([led()], regions, textureId));
  if (t.ring) write(path.join(ASSETS, 'models/block', `${id.replace(/_t4$/, '_t4')}_ring.json`), modelJson(t.ring, regions, textureId));
  write(path.join(BB_DIR, `${id}.bbmodel`), bbModel(id, all, regions, texture));
}

// ---------------------------------------------------------------- GPS
// A brass compass on the crown's south-east corner, clear of every antenna tier, the LED and the dipoles' sockets:
// a case rounded by two side strips, the dial on its top, and the needle, a model of its own that the renderer turns
// about the dial's centre (12.5, 12.5) to point north.
const GPS_CENTRE = 12.5;
const GPS_DIAL = 13.5;

/** The dial, four texels per pixel: cream, a brass rim, the copper N tick at the north edge and three brass ones. */
const dial = (u, v, w, h) => {
  const x = (u + 0.5) / w * 4 - 2;
  const z = (v + 0.5) / h * 3 - 1.5;
  if (u === 0 || u === w - 1 || v === 0 || v === h - 1) return MATERIALS.brass[2];
  if (Math.abs(x) < 0.2 && z < -1.0) return MATERIALS.copper[1];
  if ((Math.abs(z) < 0.2 && Math.abs(x) > 1.4) || (Math.abs(x) < 0.2 && z > 1.0)) return MATERIALS.brass[1];
  return (u + v) % 7 ? MATERIALS.cream[3] : MATERIALS.cream[2];
};

const GPS_CASE = [
  box('case', 'brass', [10.5, 12, 11], [14.5, GPS_DIAL, 14], { density: 4, paint: { up: dial } }),
  box('case_north', 'brass', [11, 12, 10.5], [14, GPS_DIAL, 11]),
  box('case_south', 'brass', [11, 12, 14], [14, GPS_DIAL, 14.5])
];
const GPS_NEEDLE = [
  box('needle_north', 'led', [12.25, GPS_DIAL, 11.1], [12.75, GPS_DIAL + 0.25, GPS_CENTRE]),
  box('needle_south', 'cream', [12.25, GPS_DIAL, GPS_CENTRE], [12.75, GPS_DIAL + 0.25, 13.9]),
  box('pivot', 'brass', [12.25, GPS_DIAL, 12.25], [12.75, GPS_DIAL + 0.5, 12.75])
];
{
  const all = [...GPS_CASE, ...GPS_NEEDLE];
  const { regions, png: texture } = packAtlas(all);
  const textureId = 'create_rc:block/rcu_gps';
  write(path.join(ASSETS, 'textures/block/rcu_gps.png'), texture);
  write(path.join(ASSETS, 'models/block/rcu_gps.json'), modelJson(GPS_CASE, regions, textureId));
  write(path.join(ASSETS, 'models/block/rcu_gps_needle.json'), modelJson(GPS_NEEDLE, regions, textureId));
  write(path.join(BB_DIR, 'rcu_gps.bbmodel'), bbModel('rcu_gps', all, regions, texture));
}

// ---------------------------------------------------------------- item sprites
// 16x16, '.' transparent. Each sprite shows the antenna standing on its collar, tier pins at the foot.
const SPRITE_PALETTE = {
  '.': null,
  k: '#2B2B2B', d: '#3B3B3C', g: '#464647', a: '#686C68', A: '#9AA49D',
  c: '#6B3422', C: '#9A5038', o: '#C87456', O: '#E3826C',
  b: '#724731', B: '#9E6947', y: '#BF8E55', Y: '#F7CB6C',
  p: '#D4C2A4', P: '#F9F2DE',
  q: '#A9566F', Q: '#C97A92', r: '#E8A6B8', R: '#F5C9D3',
  v: '#1C1530', V: '#3A2C5C', e: '#5F9FA8', E: '#B5F2EC', w: '#E6FFFB', m: '#7B4FD0', M: '#C29BFF', n: '#EAD9FF',
  x: '#FD0000'
};
const SPRITES = {
  // A brass pocket compass with its bail, the needle's red end to the north-east.
  gps_module: [
    '......kkkk......',
    '.....kYyyBk.....',
    '.....kkbbkk.....',
    '....kkYYYYkk....',
    '...kYYYYYYYyk...',
    '..kYYpPCCPPPyk..',
    '..kYpPPPPPxPBk..',
    '.kYYPPPPPxPPBBk.',
    '.kYPPPPbbPPPpBk.',
    '.kYPPPpbbPPpPBk.',
    '.kYYPPaPPPpPBBk.',
    '..kYpaPPPpPPBk..',
    '..kyPPPPpPPBBk..',
    '...kyBBBBBBBk...',
    '....kkBBBBkk....',
    '......kkkk......'
  ],
  copper_antenna: [
    '.......Y........',
    '......YYy.......',
    '.......o........',
    '.......O........',
    '.......o........',
    '.......C........',
    '.......o........',
    '.......O........',
    '.......o........',
    '.......C........',
    '.......o........',
    '......oOo.......',
    '......CoC.......',
    '.....gdkdg......',
    '....kddxddk.....',
    '.....kkOkk......'
  ],
  brass_antenna: [
    '.......Y........',
    '.......y........',
    '.......A........',
    '.......a........',
    '.......A........',
    '..yYYYYyYYYYy...',
    '.......d........',
    '.......g........',
    '.......d........',
    '......YyY.......',
    '......yYy.......',
    '......ByB.......',
    '......yBy.......',
    '.....gdkdg......',
    '....kddxddk.....',
    '.....kYkYk......'
  ],
  dish_antenna: [
    '.......rRr......',
    '.....rPPPPPr....',
    '....rPpPPPpPr...',
    '...rPpPPPPPpPr..',
    '...rPPPyoyPPPr..',
    '...rPpPPyPPpPr..',
    '....rPpPPPpPr...',
    '.....rPPPPPr....',
    '......rQQQr.....',
    '.....y.ggg.y....',
    '.....yyyyyyy....',
    '.......dkd......',
    '.......gdg......',
    '.....qQrQQq.....',
    '....qQQxQQQq....',
    '.....qRqRqR.....'
  ],
  aether_antenna: [
    '.......n........',
    '......nMn.......',
    '.....nMmMn......',
    '......nMn.......',
    '.......w........',
    '....MmmEmmM.....',
    '.......E........',
    '.......e........',
    '....MmmEmmM.....',
    '.......E........',
    '.......e........',
    '....MmmEmmM.....',
    '.....m.V.m......',
    '.....mVvVm......',
    '....vVVxVVv.....',
    '....vMvMvMvM....'
  ]
};
for (const [item, rows] of Object.entries(SPRITES)) {
  const rgba = Buffer.alloc(16 * 16 * 4);
  rows.forEach((row, y) => {
    if (row.length !== 16) throw new Error(`${item} row ${y} is ${row.length} wide`);
    [...row].forEach((ch, x) => {
      if (!(ch in SPRITE_PALETTE)) throw new Error(`unknown sprite char ${ch}`);
      const hex = SPRITE_PALETTE[ch];
      const c = hex ? rgb(hex) : [0, 0, 0, 0];
      c.forEach((value, k) => { rgba[(y * 16 + x) * 4 + k] = value; });
    });
  });
  write(path.join(ASSETS, 'textures/item', `${item}.png`), png(16, 16, rgba));
}
console.log('rcu antennas: 4 tiers, ring, GPS and item sprites written');
