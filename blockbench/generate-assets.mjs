#!/usr/bin/env node
// The GUI icons, the mod icon and the sounds. Blocks and items come from their .bbmodel (tools/export_block.py and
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

function hexToRgba(hex) {
  if (!hex) return [0, 0, 0, 0];
  const n = parseInt(hex.slice(1), 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255, 255];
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
// 2. PALETTE & PIXEL MAP OF THE MOD ICON'S GOGGLES
// ============================================================================
const GOGGLES_PALETTE = {
  '.': null,
  k: '#2B2B2B', d: '#353535', m: '#3B3B3C', g: '#464647', G: '#525255',
  i: '#353438', I: '#3F3E42', f: '#494848', F: '#595858', s: '#676161', S: '#757171',
  c: '#6B3422', r: '#904931', R: '#A75A40', o: '#C26B4C', O: '#C87456', p: '#D67B5B', P: '#E3826C',
  n: '#9AA49D',
  b: '#9E6947', B: '#CEA05A', y: '#F7CB6C', Y: '#FFEB8C',
  w: '#301E0E', W: '#3A2411', u: '#4F3118', U: '#5A3E1E',
  l: '#13161D', L: '#171B23', v: '#20232A', V: '#282C37', z: '#333846',
  e: '#5059AB', E: '#5371C6',
  x: '#460000', X: '#580101', q: '#AE0000', Q: '#FD0000',
  t: '#6BE06B'
};

const GOGGLES_SPRITE_BOUND = [
  '................', '.............y..', '.............P..', '...kkkkkkk...r..',
  '..kdggmmdgk..g..', '..kdm...mdk.cPc.', '..iii...iii.cOc.', '.iSSsfnfSSsicoc.',
  '.iEeLfQfEzLicQc.', '.ieLvfiivLvicqc.', '.iLVvf.fLVvicoc.', '.isFFi.iFFficrc.',
  '..iii...iii.ccc.', '................', '................', '................'
];

// ============================================================================
// 3. 64x16 GUI ICON ATLAS & 512x512 MOD ICON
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

function generateModIconPng() {
  const S = 512;
  const rgba = Buffer.alloc(S * S * 4);
  const slateBg = hexToRgba('#1D2228');
  const slateSurface = hexToRgba('#2A3038');
  const copperDark = hexToRgba('#904931');
  const copperMid = hexToRgba('#C87456');
  const copperHi = hexToRgba('#E3826C');
  const mint = hexToRgba('#6BE06B');

  function fillCircle(cx, cy, rad, col) {
    const r2 = rad * rad;
    const x0 = Math.max(0, Math.floor(cx - rad)), x1 = Math.min(S - 1, Math.ceil(cx + rad));
    const y0 = Math.max(0, Math.floor(cy - rad)), y1 = Math.min(S - 1, Math.ceil(cy + rad));
    for (let y = y0; y <= y1; y++) {
      for (let x = x0; x <= x1; x++) {
        if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r2) setPixel(rgba, S, x, y, col);
      }
    }
  }

  function fillRoundedRect(x0, y0, w, h, rad, col) {
    for (let y = y0; y < y0 + h; y++) {
      for (let x = x0; x < x0 + w; x++) {
        const dx = Math.max(0, x0 + rad - x, x - (x0 + w - 1 - rad));
        const dy = Math.max(0, y0 + rad - y, y - (y0 + h - 1 - rad));
        if (dx * dx + dy * dy <= rad * rad) setPixel(rgba, S, x, y, col);
      }
    }
  }

  // Outer badge with copper bevel frame
  fillRoundedRect(16, 16, 480, 480, 64, copperDark);
  fillRoundedRect(24, 24, 464, 464, 56, copperMid);
  fillRoundedRect(38, 38, 436, 436, 46, slateBg);
  fillRoundedRect(54, 54, 404, 404, 34, slateSurface);

  // Subtle blueprint grid inside badge
  const gridCol = [246, 237, 216, 22];
  for (let i = 64; i < 448; i += 32) {
    for (let j = 64; j < 448; j++) {
      const idx1 = (i * S + j) * 4;
      rgba[idx1] = Math.min(255, rgba[idx1] + 10);
      rgba[idx1 + 1] = Math.min(255, rgba[idx1 + 1] + 10);
      rgba[idx1 + 2] = Math.min(255, rgba[idx1 + 2] + 8);
      const idx2 = (j * S + i) * 4;
      rgba[idx2] = Math.min(255, rgba[idx2] + 10);
      rgba[idx2 + 1] = Math.min(255, rgba[idx2 + 1] + 10);
      rgba[idx2 + 2] = Math.min(255, rgba[idx2 + 2] + 8);
    }
  }
  void gridCol;

  // Corner rivets
  [[72, 72], [440, 72], [72, 440], [440, 440]].forEach(([rx, ry]) => {
    fillCircle(rx, ry, 11, copperDark);
    fillCircle(rx - 2, ry - 2, 7, copperHi);
  });

  // RF wave arcs radiating from top-right of the goggles antenna
  const arcCx = 342, arcCy = 152;
  for (let y = 58; y < 220; y++) {
    for (let x = 300; x < 446; x++) {
      const dx = x - arcCx, dy = y - arcCy;
      if (dx < -10 || dy > 10) continue;
      const d = Math.hypot(dx, dy);
      if (d >= 36 && d <= 48) setPixel(rgba, S, x, y, copperHi);
      else if (d >= 64 && d <= 76) setPixel(rgba, S, x, y, mint);
    }
  }

  // Pixel-crisp 20x scaled Goggles sprite centered in badge
  const scale = 22;
  const ox = Math.floor((S - 16 * scale) / 2) - 8;
  const oy = Math.floor((S - 16 * scale) / 2) + 28;
  for (let r = 0; r < 16; r++) {
    for (let c = 0; c < 16; c++) {
      const ch = GOGGLES_SPRITE_BOUND[r][c];
      if (!GOGGLES_PALETTE[ch]) continue;
      const col = hexToRgba(GOGGLES_PALETTE[ch]);
      for (let py = 0; py < scale; py++) {
        for (let px = 0; px < scale; px++) {
          setPixel(rgba, S, ox + c * scale + px, oy + r * scale + py, col);
        }
      }
    }
  }
  return encodePng(S, S, rgba);
}

// ============================================================================
// 4. WAV SYNTHESIZER + FFMPEG VORBIS .OGG ENCODER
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
// 5. RUN PIPELINE
// ============================================================================
function main() {
  // 1) GUI icons (64x16) & Mod icon (512x512)
  writeFileEnsure(path.join(ASSETS, 'textures/gui/rc_icons.png'), generateGuiIconsPng());
  writeFileEnsure(path.join(ASSETS, 'icon.png'), generateModIconPng());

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
