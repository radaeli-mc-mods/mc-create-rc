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
//   models/item/<id>.json                            the inventory model: every group, the telescopic antenna
//                                                    retracted (each section shows 1 unit, DESIGN-CONTROLE T2)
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

for (const g of groups) {
  const dz = g.name.startsWith('ant_') ? ANTENNA_SHIFT : 0;
  const elements = g.elements.map(e => mcElement(shifted(e, dz)));
  for (const e of elements) {
    if ([...e.from, ...e.to].some(v => v < -16 || v > 32)) throw new Error(`${g.name}/${e.name} is outside -16..32`);
  }
  write(`models/item/${id}/${g.name}.json`, partModel(elements, id));
  write(`models/item/${id}/${g.name}_bound.json`, partModel(elements, `${id}_bound`));
}

// ---------------------------------------------------------------- inventory model, antenna retracted
const sections = groups.filter(g => /^ant_section_\d+$/.test(g.name)).sort((a, b) => a.name.localeCompare(b.name));
const base = sections.length ? Math.max(...sections[0].elements.map(e => e.to[2])) : 0;
function retracted(e, g) {
  const out = mcElement(e);
  if (g.name.startsWith('ant_section_')) {
    const k = sections.indexOf(g);
    const length = e.to[2] - e.from[2];
    const front = base - (k + 1);
    out.from = [e.from[0], e.from[1], front];
    out.to = [e.to[0], e.to[1], front + 1];
    for (const [face, f] of Object.entries(out.faces)) {
      const uv = f.uv.slice();
      if (face === 'east' || face === 'west') uv[2] = round(uv[0] + (uv[2] - uv[0]) / length);
      if (face === 'up' || face === 'down') uv[3] = round(uv[1] + (uv[3] - uv[1]) / length);
      f.uv = uv;
    }
  } else if (g.name === 'ant_tip') {
    const shift = (base - sections.length - 1) - e.from[2];
    out.from = [e.from[0], e.from[1], e.from[2] + shift];
    out.to = [e.to[0], e.to[1], e.to[2] + shift];
  }
  return out;
}
const inventory = {
  credit: 'Create: RC, exported from blockbench/' + path.relative(path.join(ROOT, 'blockbench'), source).replaceAll('\\', '/'),
  textures: { 0: `create_rc:item/${id}`, particle: `create_rc:item/${id}` },
  elements: groups.flatMap(g => g.elements.map(e => retracted(e, g))),
  display: bb.display || {},
};
write(`models/item/${id}.json`, json(inventory));

console.log(`Exported ${id}: ${groups.length} groups (${groups.map(g => `${g.name}:${g.elements.length}`).join(', ')}), ${bb.elements.length} cubes.`);
