// Turns the recordings of raw/ into H.264 clips 1920 pixels high in public/footage, with the same names.
// Usage: npm run clips            all of them
//        npm run clips -- flyby   only the named takes
import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, readdirSync } from 'node:fs';
import { join, parse } from 'node:path';

const RAW = 'raw';
const OUT = 'public/footage';
const only = process.argv.slice(2);

if (!existsSync(RAW)) {
  console.error(`Put the recordings in ${RAW}/, each with the name of its take (see src/data/scenes.ts).`);
  process.exit(1);
}
mkdirSync(OUT, { recursive: true });
const recordings = readdirSync(RAW).filter((file) => /\.(mp4|mkv|mov)$/i.test(file) && (!only.length || only.includes(parse(file).name)));
for (const file of recordings) {
  const out = join(OUT, `${parse(file).name}.mp4`);
  console.log(`${file} -> ${out}`);
  const { status, error } = spawnSync(
    'ffmpeg',
    ['-y', '-v', 'error', '-i', join(RAW, file), '-vf', 'scale=-2:1920:flags=lanczos,fps=60', '-c:v', 'libx264', '-crf', '14', '-preset', 'fast',
      '-pix_fmt', 'yuv420p', '-g', '30', '-c:a', 'aac', '-b:a', '320k', '-movflags', '+faststart', out],
    { stdio: 'inherit' },
  );
  if (error || status !== 0) {
    console.error(error ? `ffmpeg did not start: ${error.message}` : `ffmpeg failed on ${file}`);
    process.exit(1);
  }
}
console.log(`${recordings.length} clips ready`);
