// Stages the models that prepare-assets renders: the mod's textures plus one flat model per picture, composed
// from the exported models in the pose they have in game (TransmitterShape, RcuAntennaRenderer): antennas out, the
// T3's lid open, each antenna on its RCU. Flat items become a one-face model of their icon.
// Output: tools/media-kit/.cache/resources (outside git), as create_rc:media_kit/<name>.
// cli.mjs runs this before prepare-assets; alone: node tools/media-kit/stage-resources.mjs
import { readFileSync } from "node:fs";
import fs from "node:fs/promises";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { findKitRoot } from "./shared.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../src/main/resources/assets/create_rc");
const out = path.join(here, ".cache/resources/assets/create_rc");

// export-transmitter.mjs exports the antenna parts moved by this much in z.
const ANTENNA_SHIFT = 16;
// TransmitterShape.BASIC and ADVANCED: the mast's hinge and the lid's.
const MAST = { angle: -90, axis: "y", origin: [14, 3, 3] };
const LID = { angle: -105, axis: "x", origin: [8, 5, 1] };

const json = (name) => JSON.parse(readFileSync(path.join(assets, `models/${name}.json`), "utf8"));

// The elements of a model with their textures resolved, shifted and turned as a whole.
function part(name, { shift = 0, rotation } = {}) {
  const model = json(name);
  return model.elements.map((element) => {
    if (rotation && element.rotation) throw Error(`${name}: ${element.name} is already rotated`);
    const move = ([x, y, z]) => [x, y, z + shift];
    const faces = Object.fromEntries(
      Object.entries(element.faces).map(([side, face]) => {
        let texture = face.texture;
        while (texture.startsWith("#")) texture = model.textures[texture.slice(1)];
        return [side, { ...face, texture }];
      }),
    );
    const own = element.rotation && { ...element.rotation, origin: move(element.rotation.origin) };
    return { ...element, from: move(element.from), to: move(element.to), faces, rotation: rotation ?? own };
  });
}

// The corners of each face, clockwise from its texture's top left, as 0 (from) or 1 (to) on each axis.
const CORNERS = {
  north: ["110", "010", "000", "100"],
  south: ["011", "111", "101", "001"],
  east: ["111", "110", "100", "101"],
  west: ["010", "011", "001", "000"],
  up: ["010", "110", "111", "011"],
  down: ["001", "101", "100", "000"],
};
// What was at the front (north) goes to the top, about the block's middle: the mount of a camera facing up. The boxes
// themselves are turned, not given a rotation, so that each face gets the light of the side it ends on.
const FRONT_TO_TOP = { north: "up", up: "south", south: "down", down: "north", east: "east", west: "west" };
function standing(elements) {
  return elements.map((element) => {
    if (element.rotation) throw Error(`${element.name} is already rotated`);
    const { from: [x0, y0, z0], to: [x1, y1, z1] } = element;
    const faces = Object.entries(element.faces).map(([side, face]) => {
      const turned = CORNERS[side].map(([x, y, z]) => `${x}${1 - z}${y}`);
      const now = FRONT_TO_TOP[side];
      const quarters = CORNERS[now].indexOf(turned[0]);
      return [now, { ...face, rotation: ((face.rotation ?? 0) + quarters * 90) % 360 }];
    });
    return { ...element, from: [x0, 16 - z1, y0], to: [x1, 16 - z0, y1], faces: Object.fromEntries(faces) };
  });
}

// A connected transmitter (the "_bound" parts), but for the parts that move as one with the lid or the mast.
async function transmitter(id, poses) {
  const names = (await fs.readdir(path.join(assets, "models/item", id)))
    .filter((file) => file.endsWith("_bound.json"))
    .map((file) => file.slice(0, -5));
  return names.flatMap((name) => {
    const antenna = name.startsWith("ant_");
    const pose = Object.entries(poses).find(([prefix]) => name.startsWith(prefix))?.[1];
    return part(`item/${id}/${name}`, { shift: antenna ? -ANTENNA_SHIFT : 0, rotation: pose });
  });
}

const unit = (...parts) => ["remote_control_unit_powered", ...parts].flatMap((name) => part(`block/${name}`));

async function icon(name) {
  const sharp = createRequire(path.join(findKitRoot(), "package.json"))("sharp");
  const { data, info } = await sharp(path.join(assets, `textures/item/${name}.png`))
    .ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const xs = [], ys = [];
  for (let i = 0; i < info.width * info.height; i++)
    if (data[i * 4 + 3]) xs.push(i % info.width), ys.push(Math.floor(i / info.width));
  const unitsPerTexel = 16 / info.width;
  const [left, right] = [Math.min(...xs), Math.max(...xs) + 1].map((n) => n * unitsPerTexel);
  const [top, bottom] = [Math.min(...ys), Math.max(...ys) + 1].map((n) => n * unitsPerTexel);
  return [{
    from: [left, 16 - bottom, 8], to: [right, 16 - top, 8],
    faces: { south: { uv: [left, top, right, bottom], texture: `create_rc:item/${name}` } },
  }];
}

export async function stage() {
  await fs.rm(out, { recursive: true, force: true });
  await fs.cp(path.join(assets, "textures"), path.join(out, "textures"), { recursive: true });
  await fs.mkdir(path.join(out, "models/media_kit"), { recursive: true });

  const models = {
    basic_controller: await transmitter("basic_controller", { ant_mast: MAST }),
    intermediate_controller: await transmitter("intermediate_controller", {}),
    advanced_controller: await transmitter("advanced_controller", { keypad: LID }),
    remote_control_unit: unit("remote_control_unit_dipoles"),
    gps_module: unit("remote_control_unit_dipoles", "rcu_gps", "rcu_gps_needle"),
    copper_antenna: unit("rcu_antenna_t1", "rcu_antenna_t1_led"),
    brass_antenna: unit("rcu_antenna_t2", "rcu_antenna_t2_led"),
    dish_antenna: unit("rcu_antenna_t3", "rcu_antenna_t3_led", "rcu_antenna_t3_yoke", "rcu_antenna_t3_dish"),
    ender_antenna: unit("rcu_antenna_t4", "rcu_antenna_t4_led", "rcu_antenna_t4_hoop", "rcu_antenna_t4_crystal"),
    // On its base (facing up), the head at its 90 degree angle: turned back by as much, it looks ahead.
    fpv_camera: [...standing(part("block/fpv_camera_observing")), ...part("block/fpv_camera_head_observing")],
    fpv_goggles: ["strap_bound", "optic_bound", "lens_live"].flatMap((name) => part(`item/fpv_goggles_worn_${name}`)),
    label_gun: part("item/label_gun_held"),
  };
  for (const name of ["copper_antenna", "brass_antenna", "dish_antenna", "ender_antenna", "gps_module"])
    models[`${name}_item`] = await icon(name);

  for (const [name, elements] of Object.entries(models)) {
    // The renderer takes textures by key: one key per texture the parts use.
    const ids = [...new Set(elements.flatMap((e) => Object.values(e.faces).map((face) => face.texture)))];
    const keyed = elements.map((e) => ({
      ...e,
      faces: Object.fromEntries(Object.entries(e.faces).map(([side, face]) => [side, { ...face, texture: `#${ids.indexOf(face.texture)}` }])),
    }));
    await fs.writeFile(path.join(out, `models/media_kit/${name}.json`), JSON.stringify({ textures: { ...ids }, elements: keyed }));
  }
  console.log(`Staged ${Object.keys(models).length} posed models.`);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    await stage();
  } catch (error) {
    console.error(`Media kit: ${error.message}`);
    process.exitCode = 1;
  }
}
