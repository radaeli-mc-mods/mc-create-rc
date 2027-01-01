// The logo of the CurseForge and Modrinth pages: the T2 in the middle facing the viewer, its antenna partly in, with the
// FPV Goggles hanging by their strap from that antenna and reaching out of the blueprint disc that Fly By Instruments and
// the other mods use. The pieces have the disc's own white rim around them.
//   docs/gallery/logo.png   512x512, transparent outside the disc and the pieces
// Both pieces stand in one 3D scene, so the strap really goes round the antenna. The mod list's icon is another picture
// (blockbench/tools/logo.py).
// Usage (repository root): node tools/media-kit/render-logo.mjs
import path from "node:path";
import { fileURLToPath } from "node:url";
import { THREE, draw, faces, outline, placement, sharp } from "./scene.mjs";
import { stage } from "./stage-resources.mjs";

const OUT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../../docs/gallery/logo.png");
const SIZE = 512;
// Drawn larger and then reduced.
const DRAWN = SIZE * 2;

const SCENE = {
  // The disc's width in pixels, against the left side, and the margin around everything: the goggles reach out of it.
  disc: 460, margin: 3,
  // Degrees of the camera. The T2's body is in the middle of the disc, `lower` pixels under its centre.
  fov: 22, lower: 14,
  light: [-0.35, 0.6, 0.75],
  // Turned in degrees about the middle of its body: 90 on x is straight at the viewer, less leans it back.
  t2: { rotation: [57, 0, 0] },
  // How much of each of the antenna's four sections is out, of 6 model pixels (1 is stowed).
  section: 2,
  // The point of the goggles that is on the antenna's axis (model pixels), how far up from the antenna's foot, and their
  // turn in the scene (x towards the viewer, less than 0 is looking up; 180 on y is facing them; z to the left). They
  // hang, so it does not follow the T2's: the strap's high side is hooked on the antenna and the rest droops to the right.
  // Keep the two models' boxes apart when this changes; here the strap only touches the antenna.
  goggles: { ring: [12.1, 11.22, 7.27], up: 3.7, rotation: [-18.5, 166.5, -34] },
};

// Where the antenna leaves its sleeve; it goes up along -z.
const FOOT = [14, 5, 3];

// The disc, redrawn from the layer "Background" of Fly By Instruments' docs/gallery/logo.psd (250 px) to stay sharp at
// this size: same grid, colours, rim and inner shadow.
const DISC = {
  of: 250, radius: 121.9, inner: 116.1,
  paper: "#5397d2", minor: "#5ba1d9", major: "#72bcee", shade: "#0a2d4b",
  lines: [["minor", 122, 6], ["minor", 183, 6], ["major", 58, 12]],
  shadow: [[70, 0], [74, 0.005], [78, 0.017], [82, 0.035], [86, 0.075], [90, 0.118], [94, 0.163], [98, 0.215], [102, 0.272], [106, 0.329], [110, 0.371], [114, 0.399], [116.1, 0.41]],
};

// A drawing in the disc's own units, with its centre and scale on the whole square.
const onDisc = ({ x, y, scale }, drawing) => Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="${DRAWN}" height="${DRAWN}">
  <g transform="translate(${x} ${y}) scale(${scale}) translate(${-DISC.of / 2} ${-DISC.of / 2})">${drawing}</g></svg>`);

function disc(place) {
  const { of, radius, inner, lines, shadow } = DISC, c = of / 2;
  const grid = lines.map(([kind, at, width]) =>
    `<rect x="${at}" width="${width}" height="${of}" fill="${DISC[kind]}"/><rect y="${at}" width="${of}" height="${width}" fill="${DISC[kind]}"/>`).join("");
  const stops = shadow.map(([r, alpha]) => `<stop offset="${r / inner}" stop-color="${DISC.shade}" stop-opacity="${alpha}"/>`).join("");
  return onDisc(place, `<defs><clipPath id="c"><circle cx="${c}" cy="${c}" r="${inner}"/></clipPath>
    <radialGradient id="s" gradientUnits="userSpaceOnUse" cx="${c}" cy="${c}" r="${inner}">${stops}</radialGradient></defs>
    <circle cx="${c}" cy="${c}" r="${radius}" fill="#fff"/>
    <g clip-path="url(#c)"><rect width="${of}" height="${of}" fill="${DISC.paper}"/>${grid}<rect width="${of}" height="${of}" fill="url(#s)"/></g>`);
}

function places({ t2, goggles }) {
  const body = placement({ anchor: [8, 2, 8], position: [0, 0, 0], rotation: t2.rotation });
  const hook = new THREE.Vector3(FOOT[0], FOOT[1], FOOT[2] - goggles.up).applyMatrix4(body).toArray();
  return { body, worn: placement({ anchor: goggles.ring, position: hook, rotation: goggles.rotation }) };
}

// The antenna as the game draws it partly in: its four sections as long as each other, one starting where the last ends.
const SECTION = 6;
function antenna(length) {
  const pulled = SECTION - length;
  return [
    ...[0, 1, 2, 3].map((n) => ({
      parts: [`ant_section_${n + 1}`], origin: [FOOT[0], FOOT[1], FOOT[2] - SECTION * n],
      stretch: [1, 1, length / SECTION], move: [0, 0, pulled * n],
    })),
    { parts: ["ant_tip"], move: [0, 0, pulled * 4] },
  ];
}

// The T2's faces, its body's alone (what stands in the middle of the picture) and the goggles'.
function pieces({ section, light, ...scene }) {
  const { body, worn } = places(scene), moving = ["ant_section", "ant_tip"];
  const shade = (lit) => 0.45 + 0.7 * lit;
  const t2 = { model: "intermediate_controller", matrix: body, light, shade };
  const still = faces({ ...t2, except: moving });
  return {
    still,
    controller: [...still, ...faces({ ...t2, only: moving, poses: antenna(section) })],
    goggles: faces({ model: "fpv_goggles", matrix: worn, light, shade, glow: ["lens"] }),
  };
}

// A camera on the z axis, straight in front of the T2's body, as near as lets every piece and its outline fit when that
// body is at `centre` (drawn pixels).
function framing({ still, controller, goggles }, { fov, margin }, centre, rim) {
  const slope = Math.tan((fov * Math.PI) / 360), half = DRAWN / 2, room = (pixels) => (pixels - rim - margin * 2) / half;
  const spread = (list, x, y, distance) => {
    const box = new THREE.Box2();
    for (const { points } of list) for (let k = 0; k < 12; k += 3) {
      const reach = (distance - points[k + 2]) * slope;
      box.expandByPoint(new THREE.Vector2((points[k] - x) / reach, (points[k + 1] - y) / reach));
    }
    return box;
  };
  let x = 0, y = 0, distance = 80;
  for (let i = 0; i < 40; i++) {
    const middle = spread(still, x, y, distance).getCenter(new THREE.Vector2());
    x += middle.x * distance * slope;
    y += middle.y * distance * slope;
    const { min, max } = spread([...controller, ...goggles], x, y, distance);
    distance *= Math.max(-min.x / room(centre.x), max.x / room(DRAWN - centre.x), max.y / room(centre.y), -min.y / room(DRAWN - centre.y));
  }
  const camera = new THREE.PerspectiveCamera(fov, 1, distance * 0.3, distance * 3);
  camera.position.set(x, y, distance);
  camera.updateMatrixWorld();
  const shift = new THREE.Matrix4().makeTranslation(centre.x / half - 1, 1 - centre.y / half, 0);
  return { projection: camera.projectionMatrix.clone().premultiply(shift), view: camera.matrixWorldInverse };
}

const empty = () => sharp({ create: { width: DRAWN, height: DRAWN, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } });
const stack = (inputs) => empty().composite(inputs.map((input) => ({ input }))).png().toBuffer();
const masked = (image, mask, blend) => sharp(image).composite([{ input: mask, blend }]).png().toBuffer();
const faded = (image, strength) => sharp(image).linear([1, 1, 1, strength], [0, 0, 0, 0]).png().toBuffer();

async function compose(scene) {
  const parts = pieces(scene), all = [...parts.controller, ...parts.goggles];
  // Where the disc is, and the rim it has, which the pieces get too.
  const place = { x: scene.margin * 2 + scene.disc, y: DRAWN / 2, scale: scene.disc / DISC.radius };
  const rim = (DISC.radius - DISC.inner) * place.scale;
  const [colour, shaded] = await draw({
    layers: [
      { kind: "colour", faces: all },
      { kind: "shadow", faces: all, light: { direction: scene.light, reach: 40, blur: 2 } },
    ],
    ...framing(parts, scene, { x: place.x, y: place.y + scene.lower * 2 }, rim), width: DRAWN, height: DRAWN,
  });
  const art = await stack([colour, await faded(shaded, 0.4)]);
  const paper = await sharp(disc(place)).png().toBuffer();
  const hole = onDisc(place, `<circle cx="${DISC.of / 2}" cy="${DISC.of / 2}" r="${DISC.inner}"/>`);
  const around = await outline(art, rim, [255, 255, 255]);
  // The shadow on the paper, straight down and soft, and none on the disc's rim or outside it.
  const dropped = await empty().composite([{ input: await sharp(await outline(art, rim, [0, 0, 0])).extract({ left: 0, top: 0, width: DRAWN, height: DRAWN - 20 }).toBuffer(), left: 0, top: 20 }]).png().toBuffer();
  const shadow = await masked(await faded(await sharp(dropped).blur(16).png().toBuffer(), 0.45), hole, "dest-in");
  const whole = await stack([paper, shadow, around, art]);
  return sharp(whole).resize(SIZE, SIZE, { kernel: "lanczos3" }).png({ compressionLevel: 9 }).toBuffer();
}

await stage();
const { width, height } = await sharp(await compose(SCENE)).toFile(OUT);
console.log(`docs/gallery/logo.png: ${width}x${height}`);
