// Writes public/sfx/static.wav, the hiss of the static. The mod shows static but has no sound for it.
import { mkdirSync, writeFileSync } from 'node:fs';

const RATE = 48000;
const SECONDS = 1;
const samples = RATE * SECONDS;
const wav = Buffer.alloc(44 + samples * 2);
wav.write('RIFF', 0);
wav.writeUInt32LE(36 + samples * 2, 4);
wav.write('WAVEfmt ', 8);
wav.writeUInt32LE(16, 16);
wav.writeUInt16LE(1, 20);
wav.writeUInt16LE(1, 22);
wav.writeUInt32LE(RATE, 24);
wav.writeUInt32LE(RATE * 2, 28);
wav.writeUInt16LE(2, 32);
wav.writeUInt16LE(16, 34);
wav.write('data', 36);
wav.writeUInt32LE(samples * 2, 40);
let state = 20261231;
let last = 0;
for (let i = 0; i < samples; i++) {
  state ^= state << 13;
  state ^= state >>> 17;
  state ^= state << 5;
  const white = ((state >>> 0) / 0xffffffff) * 2 - 1;
  // Less bass than white noise, as a radio between stations
  const hiss = white - 0.6 * last;
  last = white;
  wav.writeInt16LE(Math.round(Math.max(-1, Math.min(1, hiss * 0.5)) * 32767), 44 + i * 2);
}
mkdirSync('public/sfx', { recursive: true });
writeFileSync('public/sfx/static.wav', wav);
