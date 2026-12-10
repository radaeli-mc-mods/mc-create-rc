#!/usr/bin/env node
// Seeds blockbench/transmitter-t3/advanced_controller.bbmodel from the T3 studio draft (docs/studio/controller-t3.html,
// proposal D "Abas laterais"), so the Blockbench file starts from exactly the cubes, UVs and paint the studio chose.
// The antennas are modelled fully out and the keypad open, as the renderer expects.
//
// Run once from the repository root:  node blockbench/transmitter-t3/seed-from-studio.mjs
// It overwrites the .bbmodel: after the first edit in Blockbench, the .bbmodel is the source and this script is
// not run again. Game assets come from it through blockbench/export-transmitter.mjs.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import crypto from 'node:crypto';

const ROOT = process.cwd();
const STUDIO = path.join(ROOT, 'docs', 'studio', 'controller-t3.html');
const OUT = path.join(ROOT, 'blockbench', 'transmitter-t3', 'advanced_controller.bbmodel');

// ---------------------------------------------------------------- the studio's own code, up to its UI
const html = fs.readFileSync(STUDIO, 'utf8');
const script = html.slice(html.indexOf('<script>') + '<script>'.length, html.indexOf('// ---------------------------------------------------------------- tab 1'));
const studio = new Function(`${script}; return { VARIANTS, buildVariant, rgb };`)();
const variant = studio.VARIANTS.find(v => v.id === 'D');

// The strap hooks onto the two rear corners of the top edge; the renderer draws the lugs (TransmitterShape.ADVANCED).
const state = bound => ({ bound, fpv: bound, ext: 1, kp: 1, pressed: new Set(), stick: [0, 0], sticks: null, trig: null });
const plain = studio.buildVariant(variant, state(false));
const lit = studio.buildVariant(variant, state(true));

// ---------------------------------------------------------------- PNG
const CRC = (() => { const t = new Uint32Array(256); for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; } return t; })();
const crc32 = b => { let c = 0xffffffff; for (const x of b) c = CRC[(c ^ x) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (type, data) => { const l = Buffer.alloc(4); l.writeUInt32BE(data.length); const t = Buffer.from(type); const c = Buffer.alloc(4); c.writeUInt32BE(crc32(Buffer.concat([t, data]))); return Buffer.concat([l, t, data, c]); };
function png(tex) {
  const raw = Buffer.alloc((tex.w * 4 + 1) * tex.h);
  for (let y = 0; y < tex.h; y++) Buffer.from(tex.d.buffer, y * tex.w * 4, tex.w * 4).copy(raw, y * (tex.w * 4 + 1) + 1);
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(tex.w, 0); ihdr.writeUInt32BE(tex.h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

// ---------------------------------------------------------------- groups the renderer animates (DESIGN-CONTROLE D10, D11)
// Each antenna section and tip is its own group; each keypad half (plate and rows) turns as one about its hinge.
function groupOf(name) {
  if (name.startsWith('stick_l_')) return 'stick_l';
  if (name.startsWith('stick_r_')) return 'stick_r';
  if (/^ant_(left|right)_(section_\d+|tip)$/.test(name)) return name;
  if (name.startsWith('keypad_left_')) return 'keypad_left';
  if (name.startsWith('keypad_right_')) return 'keypad_right';
  return 'body';
}
const ANTENNA = side => [1, 2, 3, 4].map(k => `ant_${side}_section_${k}`).concat(`ant_${side}_tip`);
const GROUP_ORDER = ['body', 'stick_l', 'stick_r', ...ANTENNA('left'), ...ANTENNA('right'), 'keypad_left', 'keypad_right'];
const PIVOTS = {
  body: [8, 6, 6], stick_l: [4.5, 4, 7.5], stick_r: [11.5, 4, 7.5], keypad_left: [0, 0, 8], keypad_right: [16, 0, 8],
  ...Object.fromEntries(ANTENNA('left').map(g => [g, [2, 5, 3]])), ...Object.fromEntries(ANTENNA('right').map(g => [g, [14, 5, 3]])),
};

const elements = [];
const children = Object.fromEntries(GROUP_ORDER.map(g => [g, []]));
variant.parts.forEach((p, i) => {
  const el = plain.els[i];
  const uuid = crypto.randomUUID();
  const faces = {};
  for (const face of ['north', 'east', 'south', 'west', 'up', 'down']) {
    const uv = el.x[face];
    faces[face] = { uv: uv.map(v => v * 4), texture: 0 };
  }
  const rest = p.rest;
  elements.push({
    name: p.n, box_uv: false, rescale: false, locked: false, light_emission: 0, render_order: 'default', allow_mirror_modeling: true,
    from: p.f, to: p.t, autouv: 0, color: GROUP_ORDER.indexOf(groupOf(p.n)) % 8,
    origin: rest ? rest.o : [8, 8, 8], ...(rest ? { rotation: [rest.a, 0, 0] } : {}),
    faces, type: 'cube', uuid,
  });
  children[groupOf(p.n)].push(uuid);
});
const outliner = GROUP_ORDER.map((g, i) => ({
  name: g, origin: PIVOTS[g], color: i % 8, uuid: crypto.randomUUID(), export: true, mirror_uv: false, isOpen: true,
  locked: false, visibility: true, autouv: 0, children: children[g],
}));

const texture = (name, tex) => ({
  path: '', name: `${name}.png`, folder: 'item', namespace: 'create_rc', id: name.endsWith('_bound') ? '1' : '0',
  width: 64, height: 64, uv_width: 64, uv_height: 64, particle: !name.endsWith('_bound'), render_mode: 'default',
  render_sides: 'auto', frame_time: 1, frame_order_type: 'loop', frame_order: '', frame_interpolate: false, visible: true,
  internal: true, saved: true, uuid: crypto.randomUUID(), source: `data:image/png;base64,${png(tex).toString('base64')}`,
});

const display = {
  gui: { rotation: [35, 150, 0], translation: [0, 2, 0], scale: [0.6, 0.6, 0.6] },
  ground: { rotation: [0, 0, 0], translation: [0, 2, 0], scale: [0.35, 0.35, 0.35] },
  fixed: { rotation: [-90, 0, 0], translation: [0, 0, -2], scale: [0.6, 0.6, 0.6] },
  // From node blockbench/transmitter-held-display.mjs advanced: in the hand it is the first frame of the equip motion.
  thirdperson_righthand: { rotation: [72, 0, 90], translation: [-3.3, -1.445, -4.446], scale: [0.55, 0.55, 0.55] },
  thirdperson_lefthand: { rotation: [72, 0, 90], translation: [-3.3, -1.445, -4.446], scale: [0.55, 0.55, 0.55] },
  firstperson_righthand: { rotation: [41.42, -13.69, 11.8], translation: [-3.009, 2.367, 0.102], scale: [0.5156, 0.5156, 0.5156] },
  firstperson_lefthand: { rotation: [41.42, -13.69, 11.8], translation: [-3.009, 2.367, 0.102], scale: [0.5156, 0.5156, 0.5156] },
  head: { rotation: [0, 180, 0], translation: [0, 13, 7], scale: [0.6, 0.6, 0.6] },
};

const model = {
  meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
  name: 'advanced_controller', model_identifier: 'advanced_controller', parent: '', ambientocclusion: false,
  front_gui_light: false, visible_box: [1, 1, 0], variable_placeholders: '', variable_placeholder_buttons: [],
  timeline_setups: [], unhandled_root_fields: {}, resolution: { width: 64, height: 64 },
  elements, outliner, textures: [texture('advanced_controller', plain.tex), texture('advanced_controller_bound', lit.tex)],
  display,
};
fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, JSON.stringify(model, null, 2) + '\n');
console.log(`Seeded ${path.relative(ROOT, OUT)}: ${elements.length} cubes in ${outliner.length} groups.`);
