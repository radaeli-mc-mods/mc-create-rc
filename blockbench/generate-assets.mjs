#!/usr/bin/env node
// The GUI icons and the sounds. The mod icon comes from tools/logo.py; blocks and items come from their .bbmodel (tools/export_block.py and
// export-transmitter.mjs) and from tools/icons.py.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import os from 'node:os';
import { execFileSync } from 'node:child_process';

const ROOT = process.cwd();
const ASSETS = path.join(ROOT, 'src', 'main', 'resources', 'assets', 'create_rc');

// ============================================================================
// 1. LOSSLESS PNG ENCODER (RGBA 8-bit)
// ============================================================================
const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    t[n] = c >>> 0;
  }
  return t;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crcBuf = Buffer.alloc(4);
  crcBuf.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crcBuf]);
}

function encodePng(width, height, rgba) {
  const raw = Buffer.alloc((width * 4 + 1) * height);
  for (let y = 0; y < height; y++) {
    const rowOff = y * (width * 4 + 1);
    raw[rowOff] = 0; // filter None
    rgba.copy(raw, rowOff + 1, y * width * 4, (y + 1) * width * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // RGBA
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;

  const idat = zlib.deflateSync(raw, { level: 9 });
  return Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', idat),
    pngChunk('IEND', Buffer.alloc(0))
  ]);
}

function setPixel(buf, width, x, y, rgba) {
  if (x < 0 || y < 0 || x >= width) return;
  const idx = (y * width + x) * 4;
  if (idx < 0 || idx + 3 >= buf.length) return;
  buf[idx] = rgba[0];
  buf[idx + 1] = rgba[1];
  buf[idx + 2] = rgba[2];
  buf[idx + 3] = rgba[3];
}

function writeFileEnsure(filePath, content) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  fs.writeFileSync(filePath, content);
}

// ============================================================================
// 2. 64x16 GUI ICON ATLAS
// ============================================================================
function generateGuiIconsPng() {
  const icons = [
    { name: 'camera', x: 0, y: 0, mask: ['.......', '####..#', '####.##', '####.##', '####.##', '####..#', '.......'] },
    { name: 'controller', x: 8, y: 0, mask: ['.....#.', '.....#.', '.#####.', '#.###.#', '#######', '##.#.##', '.#####.'] },
    { name: 'lock_private', x: 16, y: 0, mask: ['..###..', '.#...#.', '.#...#.', '#######', '###.###', '###.###', '.#####.'] },
    { name: 'globe_public', x: 24, y: 0, mask: ['..###..', '.#.#.#.', '#..#..#', '#######', '#..#..#', '.#.#.#.', '..###..'] },
    { name: 'users_shared', x: 32, y: 0, mask: ['.......', '.##.##.', '.##.##.', '.......', '###.###', '###.###', '.......'] },
    { name: 'signal_1', x: 40, y: 0, mask: ['.......', '.......', '.......', '.......', '.......', '#......', '#......'] },
    { name: 'signal_2', x: 48, y: 0, mask: ['.......', '.......', '.......', '.......', '..#....', '#.#....', '#.#....'] },
    { name: 'signal_3', x: 56, y: 0, mask: ['.......', '.......', '....#..', '....#..', '..#.#..', '#.#.#..', '#.#.#..'] },
    { name: 'signal_4', x: 0, y: 8, mask: ['......#', '......#', '....#.#', '....#.#', '..#.#.#', '#.#.#.#', '#.#.#.#'] },
    { name: 'player', x: 8, y: 8, mask: ['..###..', '..###..', '..###..', '.......', '.#####.', '#######', '#######'] }
  ];
  const W = 64, H = 16;
  const rgba = Buffer.alloc(W * H * 4);
  const white = [255, 255, 255, 255];
  for (const ic of icons) {
    for (let r = 0; r < 7; r++) {
      for (let c = 0; c < 7; c++) {
        if (ic.mask[r][c] === '#') setPixel(rgba, W, ic.x + c, ic.y + r, white);
      }
    }
  }
  return encodePng(W, H, rgba);
}

// ============================================================================
// 3. WAV SYNTHESIZER + FFMPEG VORBIS .OGG ENCODER
// ============================================================================
function writeMonoWav(filePath, durationSec, sampleFn) {
  const sr = 44100;
  const count = Math.floor(sr * durationSec);
  const dataBytes = count * 2;
  const buf = Buffer.alloc(44 + dataBytes);
  buf.write('RIFF', 0);
  buf.writeUInt32LE(36 + dataBytes, 4);
  buf.write('WAVE', 8);
  buf.write('fmt ', 12);
  buf.writeUInt32LE(16, 16);
  buf.writeUInt16LE(1, 20); // PCM
  buf.writeUInt16LE(1, 22); // mono
  buf.writeUInt32LE(sr, 24);
  buf.writeUInt32LE(sr * 2, 28);
  buf.writeUInt16LE(2, 32);
  buf.writeUInt16LE(16, 34);
  buf.write('data', 36);
  buf.writeUInt32LE(dataBytes, 40);
  for (let i = 0; i < count; i++) {
    const t = i / sr;
    const s = Math.max(-0.98, Math.min(0.98, sampleFn(t, durationSec)));
    buf.writeInt16LE(Math.round(s * 32767), 44 + i * 2);
  }
  fs.writeFileSync(filePath, buf);
}

function generateSounds() {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'create-rc-snd-'));
  const soundsDir = path.join(ASSETS, 'sounds');
  fs.mkdirSync(soundsDir, { recursive: true });

  const specs = [
    {
      name: 'pairing_bind',
      dur: 0.16,
      fn: (t) => {
        const click = t < 0.012 ? Math.exp(-t * 320) * Math.sin(2 * Math.PI * 1250 * t) * 0.45 : 0;
        const tone1 = (t >= 0.015 && t < 0.075)
          ? Math.exp(-(t - 0.015) * 35) * Math.sin(2 * Math.PI * 520 * (t - 0.015)) * 0.35 : 0;
        const tone2 = (t >= 0.075)
          ? Math.exp(-(t - 0.075) * 32) * Math.sin(2 * Math.PI * 698 * (t - 0.075)) * 0.38 : 0;
        return click + tone1 + tone2;
      }
    },
    {
      name: 'fpv_engage',
      dur: 0.18,
      fn: (t) => {
        const shutter = Math.exp(-t * 240) * Math.sin(2 * Math.PI * 960 * t) * 0.35;
        const pulse = (t >= 0.025)
          ? Math.exp(-(t - 0.025) * 26) * Math.sin(2 * Math.PI * (480 + 180 * (t - 0.025) / 0.155) * (t - 0.025)) * 0.34 : 0;
        return shutter + pulse;
      }
    },
    {
      name: 'camera_switch',
      dur: 0.075,
      fn: (t) => {
        const env = Math.exp(-t * 75);
        return env * (0.42 * Math.sin(2 * Math.PI * 1040 * t) + 0.18 * Math.sin(2 * Math.PI * 2080 * t));
      }
    },
    // The field of view, one step: a tick with a short glide, up when it widens and down when it narrows; at the limit,
    // two dull low ticks that go nowhere.
    {
      name: 'fov_increase',
      dur: 0.09,
      fn: (t) => {
        const click = Math.exp(-t * 420) * Math.sin(2 * Math.PI * 1900 * t) * 0.22;
        return click + Math.exp(-t * 42) * Math.sin(2 * Math.PI * (760 * t + 2600 * t * t)) * 0.36;
      }
    },
    {
      name: 'fov_decrease',
      dur: 0.09,
      fn: (t) => {
        const click = Math.exp(-t * 420) * Math.sin(2 * Math.PI * 1300 * t) * 0.22;
        return click + Math.exp(-t * 42) * Math.sin(2 * Math.PI * (760 * t - 2000 * t * t)) * 0.38;
      }
    },
    {
      name: 'fov_limit',
      dur: 0.11,
      fn: (t) => {
        const tick = (at) => (t >= at ? Math.exp(-(t - at) * 130)
          * (Math.sin(2 * Math.PI * 210 * (t - at)) + 0.4 * Math.sin(2 * Math.PI * 630 * (t - at))) * 0.42 : 0);
        return tick(0) + tick(0.055);
      }
    },
    // The transmitter raised and linked with the FPV view on (A4.4): a click and two rising tones, like pairing_bind
    // but brighter; lowering it plays the same family falling.
    {
      name: 'transmitter_connect',
      dur: 0.2,
      fn: (t) => {
        const click = t < 0.01 ? Math.exp(-t * 360) * Math.sin(2 * Math.PI * 1400 * t) * 0.4 : 0;
        const tone1 = (t >= 0.012 && t < 0.08)
          ? Math.exp(-(t - 0.012) * 38) * Math.sin(2 * Math.PI * 587 * (t - 0.012)) * 0.32 : 0;
        const tone2 = (t >= 0.08)
          ? Math.exp(-(t - 0.08) * 24) * Math.sin(2 * Math.PI * 880 * (t - 0.08)) * 0.36 : 0;
        return click + tone1 + tone2;
      }
    },
    {
      name: 'transmitter_disconnect',
      dur: 0.2,
      fn: (t) => {
        const click = t < 0.01 ? Math.exp(-t * 360) * Math.sin(2 * Math.PI * 1100 * t) * 0.36 : 0;
        const tone1 = (t >= 0.012 && t < 0.08)
          ? Math.exp(-(t - 0.012) * 38) * Math.sin(2 * Math.PI * 784 * (t - 0.012)) * 0.32 : 0;
        const tone2 = (t >= 0.08)
          ? Math.exp(-(t - 0.08) * 24) * Math.sin(2 * Math.PI * 440 * (t - 0.08)) * 0.34 : 0;
        return click + tone1 + tone2;
      }
    }
  ];

  for (const s of specs) {
    const wavPath = path.join(tmpDir, `${s.name}.wav`);
    const oggPath = path.join(soundsDir, `${s.name}.ogg`);
    writeMonoWav(wavPath, s.dur, s.fn);
    execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', wavPath, '-c:a', 'libvorbis', '-q:a', '4', oggPath], {
      stdio: 'inherit'
    });
  }
  fs.rmSync(tmpDir, { recursive: true, force: true });

  const soundsJson = {
    pairing_bind: {
      subtitle: 'subtitles.create_rc.pairing_bind',
      sounds: [{ name: 'create_rc:pairing_bind', volume: 0.45 }]
    },
    fpv_engage: {
      subtitle: 'subtitles.create_rc.fpv_engage',
      sounds: [{ name: 'create_rc:fpv_engage', volume: 0.35 }]
    },
    camera_switch: {
      subtitle: 'subtitles.create_rc.camera_switch',
      sounds: [{ name: 'create_rc:camera_switch', volume: 0.30 }]
    },
    fov_increase: {
      subtitle: 'subtitles.create_rc.fov_increase',
      sounds: [{ name: 'create_rc:fov_increase', volume: 0.35 }]
    },
    fov_decrease: {
      subtitle: 'subtitles.create_rc.fov_decrease',
      sounds: [{ name: 'create_rc:fov_decrease', volume: 0.35 }]
    },
    fov_limit: {
      subtitle: 'subtitles.create_rc.fov_limit',
      sounds: [{ name: 'create_rc:fov_limit', volume: 0.35 }]
    },
    transmitter_connect: {
      subtitle: 'subtitles.create_rc.transmitter_connect',
      sounds: [{ name: 'create_rc:transmitter_connect', volume: 0.35 }]
    },
    transmitter_disconnect: {
      subtitle: 'subtitles.create_rc.transmitter_disconnect',
      sounds: [{ name: 'create_rc:transmitter_disconnect', volume: 0.35 }]
    }
  };
  writeFileEnsure(path.join(ASSETS, 'sounds.json'), JSON.stringify(soundsJson, null, 2) + '\n');
}

// ============================================================================
// 4. RUN PIPELINE
// ============================================================================
function main() {
  // 1) GUI icons (64x16)
  writeFileEnsure(path.join(ASSETS, 'textures/gui/rc_icons.png'), generateGuiIconsPng());

  // 2) Sounds (.ogg + sounds.json)
  generateSounds();

  console.log('Generated all Create: RC assets successfully.');
}

// node blockbench/generate-assets.mjs --sounds regenerates only the sounds.
if (process.argv.includes('--sounds')) {
  generateSounds();
} else {
  main();
}
