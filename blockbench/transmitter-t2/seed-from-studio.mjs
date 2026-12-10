#!/usr/bin/env node
// Seeds blockbench/transmitter-t2/intermediate_controller.bbmodel from the T2 studio draft (docs/studio/controller-t2.html,
// layout A "Modo 2"), so the Blockbench file starts from exactly the cubes, UVs and paint the studio chose.
//
// Run once from the repository root:  node blockbench/transmitter-t2/seed-from-studio.mjs
// It overwrites the .bbmodel: after the first edit in Blockbench, the .bbmodel is the source and this script is
// not run again. Game assets come from it through blockbench/export-transmitter.mjs.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import crypto from 'node:crypto';

const ROOT = process.cwd();
const STUDIO = path.join(ROOT, 'docs', 'studio', 'controller-t2.html');
const OUT = path.join(ROOT, 'blockbench', 'transmitter-t2', 'intermediate_controller.bbmodel');

// ---------------------------------------------------------------- the studio's own code, up to its UI
const html = fs.readFileSync(STUDIO, 'utf8');
const script = html.slice(html.indexOf('<script>') + '<script>'.length, html.indexOf('// ---------------------------------------------------------------- tab 1'));
const studio = new Function(`${script}; return { VARIANTS, buildT2, ANT, rgb };`)();
const variant = studio.VARIANTS.find(v => v.id === 'A');

// The strap hooks onto the two rear corners of the top edge; the renderer draws the lugs (TransmitterRig.HOOKS).
delete variant._atlas;

const state = bound => ({ bound, fpv: bound, ext: 1, pressed: new Set(), stick: [0, 0], sticks: null, trig: null });
const plain = studio.buildT2(variant, state(false));
const lit = studio.buildT2(variant, state(true));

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
function groupOf(name) {
  if (name.startsWith('stick_l_')) return 'stick_l';
  if (name.startsWith('stick_r_')) return 'stick_r';
  if (name.startsWith('ant_section_') || name === 'ant_tip') return name;
  return 'body';
}
const GROUP_ORDER = ['body', 'stick_l', 'stick_r', 'ant_section_1', 'ant_section_2', 'ant_section_3', 'ant_section_4', 'ant_tip'];
const PIVOTS = { stick_l: [4.5, 4, 7.5], stick_r: [11.5, 4, 7.5], ant_section_1: [14, 5, 3], ant_section_2: [14, 5, 3], ant_section_3: [14, 5, 3], ant_section_4: [14, 5, 3], ant_tip: [14, 5, 3], body: [8, 6, 6] };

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
  thirdperson_righthand: { rotation: [60, 180, 0], translation: [0, 3, -2], scale: [0.4, 0.4, 0.4] },
  thirdperson_lefthand: { rotation: [60, 180, 0], translation: [0, 3, -2], scale: [0.4, 0.4, 0.4] },
  firstperson_righthand: { rotation: [20, 170, 0], translation: [0, 3, -1], scale: [0.45, 0.45, 0.45] },
  firstperson_lefthand: { rotation: [20, 170, 0], translation: [0, 3, -1], scale: [0.45, 0.45, 0.45] },
  head: { rotation: [0, 180, 0], translation: [0, 13, 7], scale: [0.6, 0.6, 0.6] },
};

const model = {
  meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
  name: 'intermediate_controller', model_identifier: 'intermediate_controller', parent: '', ambientocclusion: false,
  front_gui_light: false, visible_box: [1, 1, 0], variable_placeholders: '', variable_placeholder_buttons: [],
  timeline_setups: [], unhandled_root_fields: {}, resolution: { width: 64, height: 64 },
  elements, outliner, textures: [texture('intermediate_controller', plain.tex), texture('intermediate_controller_bound', lit.tex)],
  display,
};
fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, JSON.stringify(model, null, 2) + '\n');
console.log(`Seeded ${path.relative(ROOT, OUT)}: ${elements.length} cubes in ${outliner.length} groups.`);
