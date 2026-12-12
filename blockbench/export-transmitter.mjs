#!/usr/bin/env node
// Exports a transmitter .bbmodel to the game's assets. Run from the repository root after editing the model:
//
//   node blockbench/export-transmitter.mjs blockbench/transmitter-t2/intermediate_controller.bbmodel
//
// Writes, for an item id taken from the file name:
//   textures/item/<id>.png and <id>_bound.png        the two textures embedded in the .bbmodel
//   models/item/<id>/<group>.json and _bound.json    one model per outliner group, in the model's own coordinates,
//                                                    which the renderer moves (sticks, antenna sections). Minecraft
//                                                    refuses cubes outside -16..32, and the antenna reaches z = -22
//                                                    when out, so the ant_* groups are exported 16 further along z
//                                                    (ANTENNA_SHIFT); the renderer moves them back.
//   models/item/<id>/btn_*.json, trig_*.json          each control of the body on its own (also _bound), so the
//                                                    renderer presses and lights it; the body model leaves them out
//   models/item/<id>/full.json                       the whole model: every group, each telescopic antenna
//                                                    (ant_section_* or ant_<side>_section_*) retracted, each section
//                                                    showing 1 unit (DESIGN-CONTROLE T2), and each keypad half
//                                                    (keypad_left, keypad_right, modelled open) folded under the body
//
// Cubes keep their names, faces and rotations. UVs go from the .bbmodel's texture pixels to Minecraft's 0..16.
import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const ASSETS = path.join(ROOT, 'src', 'main', 'resources', 'assets', 'create_rc');
const source = process.argv[2];
if (!source) {
  console.error('usage: node blockbench/export-transmitter.mjs <file.bbmodel>');
  process.exit(1);
}
const id = path.basename(source, '.bbmodel');
const bb = JSON.parse(fs.readFileSync(source, 'utf8'));
const uvScale = 16 / bb.resolution.width;

const write = (rel, content) => {
  const file = path.join(ASSETS, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
};
const json = value => JSON.stringify(value, null, 2) + '\n';

// ---------------------------------------------------------------- textures
const textures = {};
for (const tex of bb.textures) {
  const name = tex.name.replace(/\.png$/, '');
  if (name !== id && name !== `${id}_bound`) throw new Error(`unexpected texture ${tex.name}; expected ${id}.png and ${id}_bound.png`);
  write(`textures/item/${name}.png`, Buffer.from(tex.source.split(',')[1], 'base64'));
  textures[name] = true;
}
if (!textures[id] || !textures[`${id}_bound`]) throw new Error('the .bbmodel needs both textures');

// ---------------------------------------------------------------- groups
const byUuid = new Map(bb.elements.map(e => [e.uuid, e]));
const groups = [];
const walk = (node, group) => {
  if (typeof node === 'string') { group.elements.push(byUuid.get(node)); return; }
  const g = group || { name: node.name, elements: [] };
  if (!group) groups.push(g);
  node.children.forEach(child => walk(child, g));
};
bb.outliner.forEach(node => {
  if (typeof node === 'string') throw new Error(`cube ${byUuid.get(node).name} is outside a group`);
  walk(node, null);
});

const round = v => Math.round(v * 1e4) / 1e4;
function mcElement(e) {
  const faces = {};
  for (const [face, f] of Object.entries(e.faces)) {
    if (!f || f.texture === null || f.texture === undefined) continue;
    faces[face] = { uv: f.uv.map(v => round(v * uvScale)), texture: '#0', ...(f.rotation ? { rotation: f.rotation } : {}) };
  }
  const out = { name: e.name, from: e.from, to: e.to, faces };
  const r = e.rotation || [0, 0, 0];
  const axis = [0, 1, 2].find(i => r[i]);
  if (axis !== undefined) out.rotation = { angle: r[axis], axis: 'xyz'[axis], origin: e.origin };
  return out;
}
const ANTENNA_SHIFT = 16;
const shifted = (e, dz) => ({ ...e, from: [e.from[0], e.from[1], e.from[2] + dz], to: [e.to[0], e.to[1], e.to[2] + dz] });
const partModel = (elements, texture) => json({ textures: { 0: `create_rc:item/${texture}`, particle: `create_rc:item/${texture}` }, elements });

// Buttons, switches, triggers and paddles of the body (btn_*, trig_*) are also exported one model each, and left
// out of the body's own model, so the renderer can press, flip and light them one by one (DESIGN-CONTROLE D5, D7).
const CONTROL = /^(btn|trig)_/;
const controls = [];
for (const g of groups) {
  if (g.name !== 'body') continue;
  for (const e of g.elements.filter(e => CONTROL.test(e.name))) {
    write(`models/item/${id}/${e.name}.json`, partModel([mcElement(e)], id));
    write(`models/item/${id}/${e.name}_bound.json`, partModel([mcElement(e)], `${id}_bound`));
    controls.push(e.name);
  }
}

for (const g of groups) {
  const dz = g.name.startsWith('ant_') ? ANTENNA_SHIFT : 0;
  const elements = g.elements.filter(e => g.name !== 'body' || !CONTROL.test(e.name)).map(e => mcElement(shifted(e, dz)));
  for (const e of elements) {
    if ([...e.from, ...e.to].some(v => v < -16 || v > 32)) throw new Error(`${g.name}/${e.name} is outside -16..32`);
  }
  write(`models/item/${id}/${g.name}.json`, partModel(elements, id));
  write(`models/item/${id}/${g.name}_bound.json`, partModel(elements, `${id}_bound`));
}

// ---------------------------------------------------------------- inventory model: antennas retracted, keypad closed
const SECTION = /^(ant_(?:[a-z]+_)?)section_(\d+)$/;
const antennas = new Map(); // prefix -> { sections: [group...] sorted, base }
for (const g of groups) {
  const m = SECTION.exec(g.name);
  if (!m) continue;
  if (!antennas.has(m[1])) antennas.set(m[1], { sections: [] });
  antennas.get(m[1]).sections.push(g);
}
for (const a of antennas.values()) {
  a.sections.sort((x, y) => x.name.localeCompare(y.name));
  a.base = Math.max(...a.sections[0].elements.map(e => e.to[2]));
}
// Keypad halves turn 180 degrees about their hinge, on the z axis at the foot of a cheek (TransmitterShape.ADVANCED).
const KEYPAD_HINGE = { keypad_left: [0, 0], keypad_right: [16, 0] };
const flip = uv => [uv[2], uv[3], uv[0], uv[1]];
function closed(out, [hx, hy]) {
  const from = out.from, to = out.to;
  out.from = [2 * hx - to[0], 2 * hy - to[1], from[2]];
  out.to = [2 * hx - from[0], 2 * hy - from[1], to[2]];
  // Turned half a turn about z: up and down, east and west trade places, and every face is upside down.
  const swap = { up: 'down', down: 'up', east: 'west', west: 'east', north: 'north', south: 'south' };
  const faces = {};
  for (const [face, f] of Object.entries(out.faces)) faces[swap[face]] = { ...f, uv: flip(f.uv) };
  out.faces = faces;
  if (out.rotation) throw new Error(`${out.name}: a rotated cube cannot fold with the keypad`);
  return out;
}
function retracted(e, g) {
  const out = mcElement(e);
  const m = SECTION.exec(g.name);
  const tip = /^(ant_(?:[a-z]+_)?)tip$/.exec(g.name);
  if (m) {
    const a = antennas.get(m[1]);
    const k = a.sections.indexOf(g);
    const length = e.to[2] - e.from[2];
    const front = a.base - (k + 1);
    out.from = [e.from[0], e.from[1], front];
    out.to = [e.to[0], e.to[1], front + 1];
    for (const [face, f] of Object.entries(out.faces)) {
      const uv = f.uv.slice();
      if (face === 'east' || face === 'west') uv[2] = round(uv[0] + (uv[2] - uv[0]) / length);
      if (face === 'up' || face === 'down') uv[3] = round(uv[1] + (uv[3] - uv[1]) / length);
      f.uv = uv;
    }
  } else if (tip && antennas.has(tip[1])) {
    const a = antennas.get(tip[1]);
    const shift = (a.base - a.sections.length - 1) - e.from[2];
    out.from = [e.from[0], e.from[1], e.from[2] + shift];
    out.to = [e.to[0], e.to[1], e.to[2] + shift];
  } else if (KEYPAD_HINGE[g.name]) {
    closed(out, KEYPAD_HINGE[g.name]);
  }
  return out;
}
const inventory = {
  credit: 'Create: RC, exported from blockbench/' + path.relative(path.join(ROOT, 'blockbench'), source).replaceAll('\\', '/'),
  textures: { 0: `create_rc:item/${id}`, particle: `create_rc:item/${id}` },
  elements: groups.flatMap(g => g.elements.map(e => retracted(e, g))),
  display: bb.display || {},
};
// The detailed model; models/item/<id>.json, written by transmitter-icons.mjs, shows it outside the GUI.
write(`models/item/${id}/full.json`, json(inventory));

console.log(`Exported ${id}: ${controls.length} controls, ${groups.length} groups (${groups.map(g => `${g.name}:${g.elements.length}`).join(', ')}), ${bb.elements.length} cubes.`);
