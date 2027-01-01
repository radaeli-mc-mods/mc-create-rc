// Composes the title artwork with the mod's pieces around it: the T2 on the left, the FPV Goggles worn by the
// right corner of CONTROL and the FPV Camera on top of CREATE. The pieces are rendered from the staged models
// through the title's own camera, so that they share its perspective, and the layers are cut by the title.
//   docs/gallery/create_remote_control_pieces.png   full size, trimmed, transparent
//   tools/media-kit/assets/title.png                the same, 1400 px wide, for the media kit hero
// Usage (repository root): node tools/media-kit/render-title.mjs [--draft <file>]
import path from "node:path";
import { fileURLToPath } from "node:url";
import { THREE, draw, faces, placement, sharp } from "./scene.mjs";
import { stage } from "./stage-resources.mjs";
import { CAMERA, CANVAS, CREATE, OUTLINE, PATCHES, PIECES, SHADOW } from "./title-scene.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const repo = path.resolve(here, "../..");
const TITLE = path.join(repo, "docs/gallery/create_remote_control.png");
const OUT_FULL = path.join(repo, "docs/gallery/create_remote_control_pieces.png");
const OUT_KIT = path.join(here, "assets/title.png");
const KIT_WIDTH = 1400;

const draft = process.argv.includes("--draft") ? process.argv[process.argv.indexOf("--draft") + 1] : undefined;
// Output pixels per pixel of the title's artwork, and how many samples each one takes on a side.
const SCALE = draft ? 0.125 : 0.5;
const SAMPLES = 2;

const size = { width: Math.round(CANVAS.width * SCALE), height: Math.round(CANVAS.height * SCALE) };

// One unit of the scene is one pixel of the artwork at the distance f, where the title is.
function projection() {
  const near = CAMERA.f * 0.2, far = CAMERA.f * 3, k = near / CAMERA.f;
  const left = (CANVAS.x - CAMERA.x) * k, top = (CAMERA.y - CANVAS.y) * k;
  return new THREE.Matrix4().makePerspective(left, left + CANVAS.width * k, top, top - CANVAS.height * k, near, far);
}

// Every layer of every piece, with the place it has among the letters.
async function render() {
  const layers = PIECES.flatMap(({ at: [x, y], near = 1, layers, light = [-0.3, 0.7, 0.65], ...piece }) => {
    const matrix = placement({ ...piece, position: [(x - CAMERA.x) / near, (CAMERA.y - y) / near, -CAMERA.f / near] });
    const shade = (lit) => 0.45 + 0.7 * lit;
    return layers.map(({ depth, clip, ...parts }) => {
      const plane = clip && new THREE.Plane(new THREE.Vector3(...clip.normal), clip.constant).applyMatrix4(matrix);
      return {
        depth, kind: "colour", faces: faces({ ...piece, ...parts, matrix, light, shade }),
        clip: plane && { normal: plane.normal.toArray(), constant: plane.constant },
      };
    });
  });
  const images = await draw({ layers, projection: projection(), ...size, samples: SAMPLES });
  return layers.map(({ depth }, i) => ({ depth, image: images[i] }));
}

const blank = () => sharp({ create: { ...size, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } });
const stack = (images) => blank().composite(images.map((input) => ({ input }))).png().toBuffer();

// What surrounds an image, `radius` artwork pixels out, in one colour.
async function outline(image, radius, colour) {
  const r = Math.max(1, Math.round(radius * SCALE));
  const { data } = await sharp(image).extractChannel(3).raw().toBuffer({ resolveWithObject: true });
  const { width, height } = size;
  // Distance to the shape, by the two passes of a chamfer transform: smooth at any radius.
  const far = 1e6, d = new Float32Array(width * height);
  for (let i = 0; i < d.length; i++) d[i] = data[i] > 127 ? 0 : far;
  const D = Math.SQRT2;
  for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) {
    const i = y * width + x;
    if (x) d[i] = Math.min(d[i], d[i - 1] + 1);
    if (y) {
      d[i] = Math.min(d[i], d[i - width] + 1);
      if (x) d[i] = Math.min(d[i], d[i - width - 1] + D);
      if (x < width - 1) d[i] = Math.min(d[i], d[i - width + 1] + D);
    }
  }
  for (let y = height - 1; y >= 0; y--) for (let x = width - 1; x >= 0; x--) {
    const i = y * width + x;
    if (x < width - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
    if (y < height - 1) {
      d[i] = Math.min(d[i], d[i + width] + 1);
      if (x) d[i] = Math.min(d[i], d[i + width - 1] + D);
      if (x < width - 1) d[i] = Math.min(d[i], d[i + width + 1] + D);
    }
  }
  const out = Buffer.alloc(width * height * 4);
  for (let i = 0; i < d.length; i++) {
    out.set(colour, i * 4);
    out[i * 4 + 3] = Math.round(255 * Math.min(1, Math.max(0, r + 0.5 - d[i])));
  }
  return sharp(out, { raw: { width, height, channels: 4 } }).png().toBuffer();
}

await stage();
const layers = await render();
const titleAt = { left: Math.round(-CANVAS.x * SCALE), top: Math.round(-CANVAS.y * SCALE) };
const meta = await sharp(TITLE).metadata();
const art = await sharp(TITLE).resize(Math.round(meta.width * SCALE)).png().toBuffer();
// Patches close the holes that the generator leaves between the letters' outlines.
const patches = PATCHES.map(({ box: [x, y, w, h], colour }) =>
  `<rect x="${x - CANVAS.x}" y="${y - CANVAS.y}" width="${w}" height="${h}" fill="${colour}"/>`).join("");
const svg = (content) => Buffer.from(
  `<svg xmlns="http://www.w3.org/2000/svg" width="${size.width}" height="${size.height}" viewBox="0 0 ${CANVAS.width} ${CANVAS.height}">${content}</svg>`,
);
const title = await blank().composite([{ input: svg(patches) }, { input: art, ...titleAt }]).png().toBuffer();

const of = (depth) => layers.filter((layer) => layer.depth === depth).map((layer) => layer.image);
const lined = async (image) => [await outline(image, OUTLINE.dark, OUTLINE.colour), image];
const cut = (image, mask, blend) => sharp(image).composite([{ input: mask, blend }]).png().toBuffer();
// Back to front: what the title hides, REMOTE CONTROL, what leans on CREATE, CREATE, and what is before them all. A
// piece worn by the title has a layer on each side of it, which meet again outside its outline.
const behind = await stack(of("behind"));
const front = await stack(of("front"));
const create = await cut(title, svg(`<polygon points="${CREATE.map(([x, y]) => `${x - CANVAS.x},${y - CANVAS.y}`).join(" ")}"/>`), "dest-in");
const between = await stack(of("between"));
// The soft shadow of a layer on the title under it.
const shadow = async (image, on) => {
  const moved = await blank().composite([{ input: await cut(image, svg(`<rect width="100%" height="100%" fill="#000"/>`), "in"), left: 0, top: Math.round(SHADOW.drop * SCALE) }]).png().toBuffer();
  const soft = await sharp(moved).blur(SHADOW.blur * SCALE).linear([1, 1, 1, SHADOW.strength], [0, 0, 0, 0]).png().toBuffer();
  return cut(soft, on, "dest-in");
};
const [frontLine] = await lined(front);
const all = await stack([
  ...(await lined(behind)), title, await shadow(between, title), ...(await lined(between)), create,
  await shadow(front, title), frontLine, await cut(behind, title, "dest-out"), front,
]);
const full = await stack([await outline(all, OUTLINE.white, [255, 255, 255]), all]);

if (draft) {
  await sharp(full).flatten({ background: "#f7f1e6" }).png().toFile(draft);
  console.log(`${draft}: ${size.width}x${size.height}`);
} else {
  const trimmed = await sharp(full).trim({ threshold: 0 }).png().toBuffer();
  const whole = await sharp(trimmed).png({ compressionLevel: 9 }).toFile(OUT_FULL);
  const small = await sharp(trimmed).resize(KIT_WIDTH).png({ compressionLevel: 9 }).toFile(OUT_KIT);
  console.log(`${path.relative(repo, OUT_FULL)}: ${whole.width}x${whole.height}`);
  console.log(`${path.relative(repo, OUT_KIT)}: ${small.width}x${small.height}`);
}
