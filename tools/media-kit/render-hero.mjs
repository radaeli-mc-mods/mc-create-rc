// Renders the hero's group shot as one scene: one floor, one camera and one sun for the three pieces.
//   tools/media-kit/assets/renders/hero_group.png              transparent, framed like the other renders
//   tools/media-kit/assets/renders/hero_group.provenance.json  its sha256, which verify.mjs checks
// Usage (repository root): node tools/media-kit/render-hero.mjs [--draft <file>]
import { createHash } from "node:crypto";
import fs from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { CAMERA, LIGHT, PIECES } from "./hero-scene.mjs";
import { THREE, draw, faces, placement, rad, sharp } from "./scene.mjs";
import { stage } from "./stage-resources.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const OUT = path.join(here, "assets/renders/hero_group.png");
const draft = process.argv.includes("--draft") ? process.argv[process.argv.indexOf("--draft") + 1] : undefined;
const VIEW = draft ? { width: 1000, height: 700 } : { width: 3000, height: 2100 };
// The hero shows the group 720 px wide at twice the density: one pixel of the render is one of the hero.
const VISIBLE = 1440;
const MARGIN = 0.06;
const SIZE = Math.round(VISIBLE / (1 - 2 * MARGIN));
// The theme draws a flat contact shadow along the lowest pixel of a render. This scene has its own, so a speck that
// nobody can see stands this far under the group and, with the lineup's floor, takes the theme's out of the card.
const FOOT = 180;

// The engine's light: tops 1, fronts and sides by how much they face the sun.
const shade = (lit, normal) => (normal.y > 0.9 ? 1 : 0.5 + 0.62 * lit);

await stage();
const placed = PIECES.flatMap(({ position, turn = 0, scale = 1, anchor = [8, 0, 8], ...piece }) =>
  faces({ ...piece, matrix: placement({ anchor, position, scale, rotation: [0, turn, 0] }), light: LIGHT.direction, shade }));

const camera = new THREE.PerspectiveCamera(CAMERA.fov, VIEW.width / VIEW.height, 10, 1000);
const target = new THREE.Vector3(...CAMERA.target);
camera.position.set(0, Math.sin(rad(CAMERA.pitch)), Math.cos(rad(CAMERA.pitch))).multiplyScalar(CAMERA.distance).add(target);
camera.lookAt(target);
camera.updateMatrixWorld();

const sun = { direction: LIGHT.direction, reach: 80 };
const above = { direction: [0.001, 1, 0], reach: 80 };
const [colour, shadow, floor, contact] = await draw({
  layers: [
    { kind: "colour", faces: placed },
    { kind: "shadow", faces: placed, light: sun },
    { kind: "ground", faces: placed, light: sun },
    { kind: "ground", faces: placed, light: above },
  ],
  projection: camera.projectionMatrix, view: camera.matrixWorldInverse, ...VIEW,
});

// A black mask in the shadows' colour, softened by `blur` (in thousandths of the view's width).
async function tint(mask, blur, strength, [r, g, b]) {
  const soft = blur ? sharp(mask).blur((blur * VIEW.width) / 1000) : sharp(mask);
  const { data, info } = await soft.ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  for (let i = 0; i < data.length; i += 4) {
    data.set([r, g, b], i);
    // What is fainter than this is not seen, but would count as part of the piece when it is framed.
    const alpha = data[i + 3] * strength;
    data[i + 3] = alpha < 5 ? 0 : Math.round(alpha);
  }
  return sharp(data, { raw: { width: info.width, height: info.height, channels: 4 } }).png().toBuffer();
}
const onPieces = await sharp(colour)
  .composite([{ input: await tint(shadow, 0.6, LIGHT.pieces, [26, 20, 22]), blend: "atop" }]).png().toBuffer();
const group = await sharp({ create: { ...VIEW, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } })
  .composite([
    { input: await tint(floor, 7, LIGHT.floor, LIGHT.colour) },
    { input: await tint(contact, 3, LIGHT.contact, LIGHT.colour) },
    { input: onPieces },
  ]).png().toBuffer();

if (draft) {
  await sharp(group).flatten({ background: "#f7f1e8" }).png().toFile(draft);
  console.log(draft);
} else {
  const trimmed = await sharp(group).trim({ threshold: 0 }).png().toBuffer();
  const fitted = await sharp(trimmed).resize(VISIBLE, VISIBLE, { fit: "inside" }).png().toBuffer();
  const { width, height } = await sharp(fitted).metadata();
  const left = Math.floor((SIZE - width) / 2), top = Math.floor((SIZE - height - FOOT) / 2);
  const speck = { create: { width: 2, height: 2, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 1 / 255 } } };
  const png = await sharp({ create: { width: SIZE, height: SIZE, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } })
    .composite([{ input: fitted, left, top }, { input: speck, left: SIZE / 2 - 1, top: top + height + FOOT - 2 }]).png({ compressionLevel: 9 }).toBuffer();
  await fs.writeFile(OUT, png);
  const record = { id: "hero_group", size: SIZE, sha256: createHash("sha256").update(png).digest("hex") };
  await fs.writeFile(OUT.replace(/png$/, "provenance.json"), `${JSON.stringify({ scenes: [record] }, null, 2)}\n`);
  console.log(`hero_group.png: ${width}x${height} in ${SIZE}x${SIZE}`);
}
