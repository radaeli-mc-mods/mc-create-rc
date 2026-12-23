// Inventory icons of the three transmitters (PLANO-AJUSTES-POS-FASE-12 A4.1).
//
//   node blockbench/transmitter-icons.mjs
//
// Writes, for each tier:
//   textures/item/<id>_icon.png and <id>_icon_bound.png   16x16 front sprites, unbound and bound to an RCU (LED and
//                                                         screen lit)
//   models/item/<id>_icon.json, <id>_icon_bound.json      item/generated models of the sprites
//   models/item/<id>.json, <id>_bound.json                neoforge:separate_transforms: the sprite in the GUI, the
//                                                         detailed 3D model (<id>/full.json, from
//                                                         export-transmitter.mjs) everywhere else; <id>.json switches
//                                                         to <id>_bound.json on the create_rc:bound item property
//
// The models are flat-lit in the GUI (gui_light front); the 3D model keeps its own lighting everywhere else.
//
// The sprites are drawn with rectangles, then outlined: every empty texel touching the drawing gets the outline
// colour, so the silhouette reads at a glance. What tells the tiers apart: T1 is small with one short mast, T2 is a
// gamepad with grips and one tall antenna, T3 has two antennas and the keypad halves folded on its sides; each has the
// accent colour of its tier (copper, brass, rose).
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const ROOT = process.cwd();
const ASSETS = path.join(ROOT, 'src', 'main', 'resources', 'assets', 'create_rc');

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[n] = c >>> 0;
  }
  return table;
})();
function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = CRC_TABLE[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body));
  return Buffer.concat([len, body, crc]);
}
function encodePng(width, height, rgba) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header[8] = 8;
  header[9] = 6;
  const raw = Buffer.alloc((width * 4 + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (width * 4 + 1)] = 0;
    rgba.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
  }
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', header),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

const C = {
  outline: '#13161D',
  body: '#2B2B2B', bodyTop: '#3B3B3C', bodyLow: '#232325',
  stick: '#505351', stickTop: '#A8B3AB',
  key: '#D4C2A4', keyDark: '#949188',
  metal: '#707570', metalTip: '#A8B3AB',
  ledOff: '#460000', ledOn: '#FD0000',
  screenOff: '#282C37', screenOn: '#5371C6',
};
const ACCENT = {
  basic_controller: { dark: '#904931', light: '#C87456' },
  intermediate_controller: { dark: '#9E6947', light: '#F7CB6C' },
  advanced_controller: { dark: '#C24F82', light: '#E77AA9' },
};

class Sprite {
  constructor() {
    this.px = Array.from({ length: 16 }, () => Array(16).fill(null));
  }
  rect(x1, y1, x2, y2, color) {
    for (let y = y1; y <= y2; y++) for (let x = x1; x <= x2; x++) this.px[y][x] = color;
  }
  dot(x, y, color) {
    this.px[y][x] = color;
  }
  /** A 3x3 stick cap with its corner at x, y. */
  stick(x, y) {
    this.rect(x, y, x + 2, y + 2, C.stick);
    this.dot(x + 1, y + 1, C.stickTop);
  }
  /** Four keys in a diamond around x, y. */
  diamond(x, y, color) {
    this.dot(x, y - 1, color);
    this.dot(x - 1, y, color);
    this.dot(x + 1, y, color);
    this.dot(x, y + 1, color);
  }
  outlined() {
    const out = this.px.map(row => row.slice());
    for (let y = 0; y < 16; y++) {
      for (let x = 0; x < 16; x++) {
        if (this.px[y][x]) continue;
        const near = [[1, 0], [-1, 0], [0, 1], [0, -1]]
          .some(([dx, dy]) => this.px[y + dy]?.[x + dx]);
        if (near) out[y][x] = C.outline;
      }
    }
    return out;
  }
  png() {
    const rgba = Buffer.alloc(16 * 16 * 4);
    const px = this.outlined();
    for (let y = 0; y < 16; y++) {
      for (let x = 0; x < 16; x++) {
        const hex = px[y][x];
        if (!hex) continue;
        const i = (y * 16 + x) * 4;
        rgba[i] = parseInt(hex.slice(1, 3), 16);
        rgba[i + 1] = parseInt(hex.slice(3, 5), 16);
        rgba[i + 2] = parseInt(hex.slice(5, 7), 16);
        rgba[i + 3] = 255;
      }
    }
    return encodePng(16, 16, rgba);
  }
}

/** A body from x1 to x2, y1 to y2, lit from the top. */
function body(s, x1, y1, x2, y2) {
  s.rect(x1, y1, x2, y2, C.body);
  s.rect(x1, y1, x2, y1, C.bodyTop);
  s.rect(x1, y2, x2, y2, C.bodyLow);
}

function antenna(s, x, top, bottom) {
  s.rect(x, top + 1, x, bottom, C.metal);
  s.dot(x, top, C.metalTip);
}

const DRAW = {
  // T1: compact body, short folded-up mast at the right, one stick, WASD.
  basic_controller(s, a, bound) {
    antenna(s, 12, 3, 5);
    body(s, 2, 6, 13, 12);
    s.rect(1, 7, 1, 11, a.light);
    s.rect(14, 7, 14, 11, a.light);
    s.rect(1, 11, 1, 11, a.dark);
    s.rect(14, 11, 14, 11, a.dark);
    s.rect(3, 6, 5, 6, a.dark);
    s.stick(3, 8);
    s.diamond(11, 9, C.key);
    s.dot(7, 8, bound ? C.ledOn : C.ledOff);
    s.rect(7, 10, 8, 10, bound ? C.screenOn : C.screenOff);
  },
  // T2: gamepad with grips, two sticks and one tall telescopic antenna.
  intermediate_controller(s, a, bound) {
    antenna(s, 13, 0, 4);
    s.rect(2, 4, 4, 4, a.dark);
    body(s, 1, 5, 14, 11);
    s.rect(1, 12, 4, 13, C.body);
    s.rect(11, 12, 14, 13, C.body);
    s.rect(1, 13, 4, 13, C.bodyLow);
    s.rect(11, 13, 14, 13, C.bodyLow);
    s.rect(0, 6, 0, 11, a.light);
    s.rect(15, 6, 15, 11, a.light);
    s.rect(5, 5, 10, 5, a.dark);
    s.stick(2, 6);
    s.stick(11, 6);
    s.diamond(4, 10, C.keyDark);
    s.diamond(11, 10, C.key);
    s.dot(7, 7, bound ? C.ledOn : C.ledOff);
    s.rect(7, 9, 8, 10, bound ? C.screenOn : C.screenOff);
  },
  // T3: the T2 body with two antennas and the keypad halves folded on its sides.
  advanced_controller(s, a, bound) {
    antenna(s, 2, 0, 4);
    antenna(s, 13, 0, 4);
    body(s, 1, 5, 14, 11);
    s.rect(1, 12, 4, 13, C.body);
    s.rect(11, 12, 14, 13, C.body);
    s.rect(1, 13, 4, 13, C.bodyLow);
    s.rect(11, 13, 14, 13, C.bodyLow);
    for (const x of [0, 15]) {
      s.rect(x, 5, x, 12, a.dark);
      for (let y = 6; y <= 11; y += 2) s.dot(x, y, a.light);
    }
    s.rect(5, 5, 10, 5, a.light);
    s.stick(2, 6);
    s.stick(11, 6);
    s.diamond(4, 10, C.keyDark);
    s.diamond(11, 10, C.key);
    s.dot(6, 7, bound ? C.ledOn : C.ledOff);
    s.rect(8, 7, 9, 7, C.key);
    s.rect(7, 9, 8, 10, bound ? C.screenOn : C.screenOff);
  },
};

function write(rel, data) {
  const file = path.join(ASSETS, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, data);
}
const json = value => JSON.stringify(value, null, 2) + '\n';

const preview = process.argv[2];
const sheet = [];
// Tiers with a remodel under review (docs/PLANO-REMODELAGEM-VISUAL.md): custom_model_data=1 shows new_<id>, the same
// value TransmitterLook reads. The icon stays the current one until the icons' own phase.
const PREVIEWS = ['basic_controller'];

for (const [id, draw] of Object.entries(DRAW)) {
  for (const bound of [false, true]) {
    const s = new Sprite();
    draw(s, ACCENT[id], bound);
    const suffix = bound ? '_bound' : '';
    write(`textures/item/${id}_icon${suffix}.png`, s.png());
    write(`models/item/${id}_icon${suffix}.json`, json({
      parent: 'minecraft:item/generated',
      textures: { layer0: `create_rc:item/${id}_icon${suffix}` },
    }));
    const model = {
      loader: 'neoforge:separate_transforms',
      // The GUI light is the root model's: without this the flat sprite is lit like the 3D model, from the side, and
      // comes out dark.
      gui_light: 'front',
      base: { parent: `create_rc:item/${id}/full` },
      perspectives: { gui: { parent: `create_rc:item/${id}_icon${suffix}` } },
    };
    if (!bound) model.overrides = [{ predicate: { 'create_rc:bound': 1 }, model: `create_rc:item/${id}_bound` }];
    if (PREVIEWS.includes(id)) {
      // The last override that matches wins.
      if (!bound) {
        model.overrides.push({ predicate: { custom_model_data: 1 }, model: `create_rc:item/new_${id}` });
        model.overrides.push({ predicate: { custom_model_data: 1, 'create_rc:bound': 1 }, model: `create_rc:item/new_${id}_bound` });
      }
      const { overrides, ...look } = model;
      write(`models/item/new_${id}${suffix}.json`, json({ ...look, base: { parent: `create_rc:item/new_${id}/full` } }));
    }
    write(`models/item/${id}${suffix}.json`, json(model));
    sheet.push(s.outlined());
  }
}
if (preview) {
  // An 8x preview sheet of the six sprites, for review only.
  const scale = 8, w = 16 * scale * sheet.length + 4 * (sheet.length - 1), h = 16 * scale;
  const rgba = Buffer.alloc(w * h * 4);
  sheet.forEach((px, n) => {
    for (let y = 0; y < h; y++) for (let x = 0; x < 16 * scale; x++) {
      const hex = px[Math.floor(y / scale)][Math.floor(x / scale)] || '#8A93A2';
      const i = (y * w + n * (16 * scale + 4) + x) * 4;
      rgba[i] = parseInt(hex.slice(1, 3), 16);
      rgba[i + 1] = parseInt(hex.slice(3, 5), 16);
      rgba[i + 2] = parseInt(hex.slice(5, 7), 16);
      rgba[i + 3] = 255;
    }
  });
  fs.writeFileSync(preview, encodePng(w, h, rgba));
}
console.log(`Wrote ${sheet.length} transmitter icons.`);
