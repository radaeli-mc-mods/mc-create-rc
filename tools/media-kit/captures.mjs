// Crops the in-game captures of the project page into docs/gallery/in-game/. Take them first with
//   python blockbench/tools/compare_in_game.py media_kit
// Another folder with the same file names (1920 x 1080, GUI scale 3) can be given as an argument.
import fs from "node:fs/promises";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { findKitRoot } from "./shared.mjs";

const repo = fileURLToPath(new URL("../../", import.meta.url));
const from = path.resolve(process.argv[2] ?? path.join(repo, "runs/visual-review/jogo/media_kit"));
const out = path.join(repo, "docs/gallery/in-game");
// The screens are cut out with a little of the world around them; the view is kept whole.
const CROPS = {
  rcu_screen: { left: 632, top: 208, width: 656, height: 664 },
  transmitter_screen: { left: 464, top: 62, width: 992, height: 954 },
  fpv_hud: null,
};

const sharp = createRequire(path.join(findKitRoot(), "package.json"))("sharp");
await fs.mkdir(out, { recursive: true });
for (const [name, crop] of Object.entries(CROPS)) {
  const file = path.join(from, `${name}.png`);
  const { width, height } = await sharp(file).metadata();
  if (width !== 1920 || height !== 1080) throw Error(`${file} is ${width}x${height}, expected 1920x1080`);
  const image = sharp(file).removeAlpha();
  await (crop ? image.extract(crop) : image).png({ compressionLevel: 9 }).toFile(path.join(out, `${name}.png`));
  console.log(`Wrote docs/gallery/in-game/${name}.png`);
}
