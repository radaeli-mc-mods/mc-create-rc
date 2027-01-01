// Draws staged models (see stage-resources.mjs) as free scenes: any pose, any camera, cast shadows, several layers
// through the same view. The geometry is worked out here; the page only paints it.
// Used by render-title.mjs and render-hero.mjs.
import { readFileSync } from "node:fs";
import fs from "node:fs/promises";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { findKitRoot } from "./shared.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.join(here, ".cache/resources/assets/create_rc");
const kit = findKitRoot();
const need = createRequire(path.join(kit, "package.json"));
export const THREE = need("three");
export const sharp = need("sharp");
const { chromium } = need("playwright");
const { Color, Euler, Matrix4, SRGBColorSpace, Vector3 } = THREE;

export const rad = (degrees) => (degrees * Math.PI) / 180;
const AXES = { x: [1, 0, 0], y: [0, 1, 0], z: [0, 0, 1] };
// The corners of each face, clockwise from its texture's top left, as 0 (from) or 1 (to) on each axis.
const CORNERS = {
  north: ["110", "010", "000", "100"], south: ["011", "111", "101", "001"],
  east: ["111", "110", "100", "101"], west: ["010", "011", "001", "000"],
  up: ["010", "110", "111", "011"], down: ["001", "101", "100", "000"],
};

// A stretch and a turn about a point of the model and then a move, as the game's parts do.
function turn({ angle = 0, axis = "x", origin = [0, 0, 0], move = [0, 0, 0], stretch = [1, 1, 1] }) {
  const at = new Vector3(...origin);
  return new Matrix4().makeTranslation(at.clone().add(new Vector3(...move)))
    .multiply(new Matrix4().makeRotationAxis(new Vector3(...AXES[axis]), rad(angle)))
    .multiply(new Matrix4().makeScale(...stretch))
    .multiply(new Matrix4().makeTranslation(at.clone().negate()));
}

// Model to scene: `anchor` (model pixels) goes to `position`, scaled and turned (degrees; by default y, x, then z).
export function placement({ anchor, position, scale = 1, rotation = [0, 0, 0], order = "ZXY" }) {
  return new Matrix4().makeTranslation(...position)
    .multiply(new Matrix4().makeRotationFromEuler(new Euler(...rotation.map(rad), order)))
    .multiply(new Matrix4().makeScale(scale, scale, scale))
    .multiply(new Matrix4().makeTranslation(...anchor.map((v) => -v)));
}

// The faces of a piece in the scene, with the light each one gets. `poses` turn or move the parts whose names start
// with one of theirs, `only` and `except` pick parts, and the parts in `glow` keep their full light.
export function faces({ model, matrix, light, shade, poses = [], only, except, glow = [] }) {
  const { elements, textures } = JSON.parse(readFileSync(path.join(assets, `models/media_kit/${model}.json`), "utf8"));
  const towards = new Vector3(...light).normalize();
  const named = (list, name) => list.some((prefix) => name.startsWith(prefix));
  const out = [];
  for (const e of elements) {
    if ((only && !named(only, e.name)) || (except && named(except, e.name))) continue;
    const to = matrix.clone();
    for (const pose of poses) if (named(pose.parts, e.name)) to.multiply(turn(pose));
    if (e.rotation) to.multiply(turn(e.rotation));
    for (const [side, face] of Object.entries(e.faces)) {
      const points = CORNERS[side].map((c) => new Vector3(...[0, 1, 2].map((i) => (c[i] === "1" ? e.to : e.from)[i])).applyMatrix4(to));
      const normal = points[3].clone().sub(points[0]).cross(points[1].clone().sub(points[0])).normalize();
      const [u0, v0, u1, v1] = face.uv.map((v) => v / 16);
      const uvs = [[u0, 1 - v0], [u1, 1 - v0], [u1, 1 - v1], [u0, 1 - v1]];
      for (let i = 0; i < (face.rotation ?? 0) / 90; i++) uvs.unshift(uvs.pop());
      const lit = Math.max(0, normal.dot(towards));
      const level = named(glow, e.name) ? 1 : shade(lit, normal);
      out.push({
        texture: textures[face.texture.slice(1)],
        points: points.flatMap((p) => p.toArray()),
        uvs: uvs.flat(),
        colour: new Color().setRGB(level, level, level, SRGBColorSpace).toArray(),
        // Only what the light reaches can be in the shadow of something else.
        shaded: lit > 0.05 && !named(glow, e.name),
      });
    }
  }
  return out;
}

// Runs in the page. Layers: colour (what is seen), shadow (black where a lit face is in the shade) and ground (black
// where the floor is); they come back as PNG data URLs.
async function paint({ url, layers, textures, projection, view, width, height }) {
  const T = await import(url);
  const element = document.createElement("canvas");
  const renderer = new T.WebGLRenderer({ canvas: element, alpha: true, antialias: true, preserveDrawingBuffer: true });
  renderer.setSize(width, height);
  renderer.setClearColor(0, 0);
  renderer.localClippingEnabled = true;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = T.PCFShadowMap;
  const camera = new T.Camera();
  camera.projectionMatrix.fromArray(projection);
  camera.projectionMatrixInverse.copy(camera.projectionMatrix).invert();
  camera.matrixAutoUpdate = false;
  camera.matrix.fromArray(view).invert();
  camera.matrixWorldNeedsUpdate = true;

  const maps = {};
  for (const [id, data] of Object.entries(textures)) {
    const texture = await new T.TextureLoader().loadAsync(data);
    texture.magFilter = texture.minFilter = T.NearestFilter;
    texture.generateMipmaps = false;
    texture.colorSpace = T.SRGBColorSpace;
    maps[id] = texture;
  }
  const images = [];
  for (const layer of layers) {
    const scene = new T.Scene();
    const clippingPlanes = layer.clip ? [new T.Plane(new T.Vector3(...layer.clip.normal), layer.clip.constant)] : null;
    for (const face of layer.faces) {
      const geometry = new T.BufferGeometry();
      geometry.setAttribute("position", new T.Float32BufferAttribute(face.points, 3));
      geometry.setAttribute("uv", new T.Float32BufferAttribute(face.uvs, 2));
      geometry.setIndex([0, 2, 1, 0, 3, 2]);
      geometry.computeVertexNormals();
      const colour = new T.MeshBasicMaterial({
        map: maps[face.texture], alphaTest: 0.1, side: T.DoubleSide, color: new T.Color(...face.colour), clippingPlanes,
      });
      if (layer.kind === "ground") colour.colorWrite = colour.depthWrite = false;
      const mesh = new T.Mesh(geometry, colour);
      if (layer.kind === "shadow") {
        mesh.material = face.shaded
          ? new T.ShadowMaterial({ opacity: 1, side: T.DoubleSide, transparent: false })
          : new T.MeshBasicMaterial({ color: 0, opacity: 0, transparent: true, blending: T.NoBlending, side: T.DoubleSide });
      }
      if (layer.light) {
        mesh.castShadow = true;
        mesh.receiveShadow = layer.kind === "shadow" && face.shaded;
        mesh.customDepthMaterial = new T.MeshDepthMaterial({ depthPacking: T.RGBADepthPacking, map: maps[face.texture], alphaTest: 0.1, side: T.DoubleSide });
      }
      scene.add(mesh);
    }
    if (layer.light) {
      const { direction, reach, blur } = layer.light;
      const sun = new T.DirectionalLight(0xffffff, 1);
      sun.position.set(...direction).normalize().multiplyScalar(reach * 2);
      sun.castShadow = true;
      sun.shadow.mapSize.set(4096, 4096);
      Object.assign(sun.shadow.camera, { left: -reach, right: reach, top: reach, bottom: -reach, near: 1, far: reach * 4 });
      sun.shadow.normalBias = 0.12;
      sun.shadow.bias = -0.0008;
      sun.shadow.radius = blur ?? 1;
      scene.add(sun, sun.target);
      if (layer.kind === "ground") {
        const floor = new T.Mesh(new T.PlaneGeometry(reach * 2, reach * 2), new T.ShadowMaterial({ opacity: 1 }));
        floor.rotation.x = -Math.PI / 2;
        floor.receiveShadow = true;
        scene.add(floor);
      }
    }
    renderer.render(scene, camera);
    images.push(element.toDataURL("image/png"));
  }
  return images;
}

// Renders the layers at width x height, each sampled `samples` times on a side, as PNG buffers in the same order.
export async function draw({ layers, projection, view = new Matrix4(), width, height, samples = 2 }) {
  const ids = [...new Set(layers.flatMap((layer) => layer.faces.map((face) => face.texture)))];
  const textures = Object.fromEntries(ids.map((id) => [
    id, `data:image/png;base64,${readFileSync(path.join(assets, `textures/${id.split(":")[1]}.png`)).toString("base64")}`,
  ]));
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage();
    const three = path.join(kit, "node_modules/three/build");
    const core = (await fs.readFile(path.join(three, "three.core.js"))).toString("base64");
    const module = (await fs.readFile(path.join(three, "three.module.js"), "utf8"))
      .replaceAll("'./three.core.js'", `'data:text/javascript;base64,${core}'`);
    const images = await page.evaluate(paint, {
      url: `data:text/javascript;base64,${Buffer.from(module).toString("base64")}`,
      layers, textures, projection: projection.toArray(), view: view.toArray(), width: width * samples, height: height * samples,
    });
    return await Promise.all(images.map((png) =>
      sharp(Buffer.from(png.split(",")[1], "base64")).resize(width, height, { kernel: "lanczos3" }).png().toBuffer()));
  } finally {
    await browser.close();
  }
}

// What an image covers and up to `radius` pixels around it, in one colour ([r, g, b]), as a PNG buffer.
export async function outline(image, radius, colour) {
  const { data, info: { width, height } } = await sharp(image).extractChannel(3).raw().toBuffer({ resolveWithObject: true });
  // Distance to the shape, by the two passes of a chamfer transform: smooth at any radius.
  const d = Float32Array.from(data, (alpha) => (alpha > 127 ? 0 : 1e6));
  const pass = (from, to, step) => {
    for (let y = from[1]; y !== to[1]; y += step) for (let x = from[0]; x !== to[0]; x += step) {
      const i = y * width + x;
      for (const [dx, dy, cost] of [[-1, 0, 1], [0, -1, 1], [-1, -1, Math.SQRT2], [1, -1, Math.SQRT2]]) {
        const u = x + dx * step, v = y + dy * step;
        if (u >= 0 && u < width && v >= 0 && v < height) d[i] = Math.min(d[i], d[v * width + u] + cost);
      }
    }
  };
  pass([0, 0], [width, height], 1);
  pass([width - 1, height - 1], [-1, -1], -1);
  const out = Buffer.alloc(width * height * 4);
  for (let i = 0; i < d.length; i++) {
    out.set(colour, i * 4);
    out[i * 4 + 3] = Math.round(255 * Math.min(1, Math.max(0, radius + 0.5 - d[i])));
  }
  return sharp(out, { raw: { width, height, channels: 4 } }).png().toBuffer();
}
