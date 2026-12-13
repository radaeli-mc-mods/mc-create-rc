#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import os from 'node:os';
import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';

const ROOT = process.cwd();
const ASSETS = path.join(ROOT, 'src', 'main', 'resources', 'assets', 'create_rc');
const BB_DIR = path.join(ROOT, 'blockbench');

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
// 2. PALETTES & PIXEL MAPS (Proposal B — Approved Visual Direction)
// ============================================================================
const BLOCK_PALETTE = {
  c: '#6B3422', C: '#904931', k: '#9A5038', K: '#B26247',
  o: '#C87456', O: '#D67B5B', q: '#E3826C',
  i: '#353438', I: '#3F3E42', n: '#444444', N: '#494848',
  m: '#4F4F4F', M: '#595858', s: '#676161', S: '#757171',
  d: '#2B2B2B', D: '#353535', z: '#3B3B3C', Z: '#464647', v: '#525255',
  a: '#505351', A: '#60635F', g: '#686C68', G: '#707570',
  h: '#828784', H: '#8F9691', t: '#9AA49D', T: '#A8B3AB',
  b: '#592424', B: '#724731', u: '#9E6947', U: '#BF8E55', y: '#E4B763', Y: '#F7CB6C',
  w: '#3A2411', W: '#4F3118', e: '#5A3E1E', E: '#70522E',
  p: '#949188', P: '#D4C2A4', f: '#EEE4CE', F: '#F9F2DE',
  r: '#460000', R: '#580101',
  1: '#970000', 2: '#AE0000', 3: '#CD0000', 4: '#FD0000',
  l: '#13161D', L: '#171B23', x: '#20232A', X: '#282C37', j: '#333846', J: '#464C5F',
  5: '#5059AB', 6: '#5371C6'
};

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

// RCU Proposal B: Andesite-Slate & Copper Telemetry
const RCU_SPEC = {
  atlasSize: 64,
  elements: [
    {
      name: 'andesite_base',
      from: [0, 0, 0], to: [16, 4, 16],
      faces: {
        north: ['ddattttttttttadd', 'dZTHHHHHHHHHHTZd', 'dzGhhGGGGGGhhGzd', 'ddaaaaaaaaaaaadd'],
        south: ['ddattttttttttadd', 'dZTHHHHHHHHHHTZd', 'dzGhhGGGGGGhhGzd', 'ddaaaaaaaaaaaadd'],
        east:  ['ddattttttttttadd', 'dZTHHHHHHHHHHTZd', 'dzGhhGGGGGGhhGzd', 'ddaaaaaaaaaaaadd'],
        west:  ['ddattttttttttadd', 'dZTHHHHHHHHHHTZd', 'dzGhhGGGGGGhhGzd', 'ddaaaaaaaaaaaadd'],
        up: [
          'ddattttttttttadd', 'dZddddddddddddZd', 'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa',
          'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa',
          'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa',
          'aTdGGGGGGGGGGdTa', 'aTdGGGGGGGGGGdTa', 'dZddddddddddddZd', 'ddaaaaaaaaaaaadd'
        ],
        down: [
          'ddaaaaaaaaaaaadd', 'dZTGGGGGGGGGGTZd', 'aTGddddddddddGTa', 'aTGdzzzzzzzzdGTa',
          'aTGdzGGGGGGzdGTa', 'aTGdzGccccGzdGTa', 'aTGdzGcOOcGzdGTa', 'aTGdzGcKKcGzdGTa',
          'aTGdzGcKKcGzdGTa', 'aTGdzGcCCcGzdGTa', 'aTGdzGccccGzdGTa', 'aTGdzGGGGGGzdGTa',
          'aTGdzzzzzzzzdGTa', 'aTGddddddddddGTa', 'dZAAAAAAAAAAAAZd', 'ddaaaaaaaaaaaadd'
        ]
      }
    },
    {
      name: 'coil_waist',
      from: [1, 4, 1], to: [15, 7, 15],
      faces: {
        north: ['dcOqqOOOOqqOcd', 'dcKooKKKKooKcd', 'dcCCCkkkkCCCcd'],
        south: ['dcOqqOOOOqqOcd', 'dcKooKKKKooKcd', 'dcCCCkkkkCCCcd'],
        east:  ['dcOqqOOOOqqOcd', 'dcKooKKKKooKcd', 'dcCCCkkkkCCCcd'],
        west:  ['dcOqqOOOOqqOcd', 'dcKooKKKKooKcd', 'dcCCCkkkkCCCcd'],
        up: Array(14).fill('dCCCCCCCCCCCCd').map((r, idx) => (idx === 0 || idx === 13) ? 'dddddddddddddd' : r),
        down: Array(14).fill('dCCCCCCCCCCCCd').map((r, idx) => (idx === 0 || idx === 13) ? 'dddddddddddddd' : r)
      }
    },
    {
      name: 'andesite_crown',
      from: [0, 7, 0], to: [16, 12, 16],
      faces: {
        north: ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGdrRRRRRRrdGZd', 'dzAdrrrrrrrrdAzd', 'ddaaaddddddaaadd'],
        south: ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGdrRRRRRRrdGZd', 'dzAdrrrrrrrrdAzd', 'ddaaaddddddaaadd'],
        east:  ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGdrRRRRRRrdGZd', 'dzAdrrrrrrrrdAzd', 'ddaaaddddddaaadd'],
        west:  ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGdrRRRRRRrdGZd', 'dzAdrrrrrrrrdAzd', 'ddaaaddddddaaadd'],
        up: [
          'ddaaaaaaaaaaaadd', 'dZTttttttttttTZd', 'aTHHGGGGGGGGHHTa', 'aTGddddddddddGTa',
          'aTGdzzzzzzzzdGTa', 'aTGdzddPPddzdGTa', 'aTGdzdOOOOdzdGTa', 'aTccOODddDOOccTa',
          'aTccKKDddDKKccTa', 'aTGdzdKKKKdzdGTa', 'aTGdzddPPddzdGTa', 'aTGdzzzzzzzzdGTa',
          'aTGddddddddddGTa', 'aTHGGGGGGGGGGHTa', 'dZAAAAAAAAAAAAZd', 'ddaaaaaaaaaaaadd'
        ],
        down: Array(16).fill('aAdGGGGGGGGGGdAa').map((r, idx) => (idx === 0 || idx === 15) ? 'ddaaaaaaaaaaaadd' : ((idx === 1 || idx === 14) ? 'dZddddddddddddZd' : r))
      }
    },
    {
      name: 'status_dome',
      from: [6, 12, 6], to: [10, 14, 10],
      faces: {
        north: ['cOOc', 'dRRd'], south: ['cOOc', 'dRRd'], east: ['cOOc', 'dRRd'], west: ['cOOc', 'dRRd'],
        up: ['cOOc', 'ORrK', 'OrrK', 'cKKc'], down: Array(4).fill('dddd')
      }
    },
    {
      name: 'dipole_west',
      from: [2, 12, 7], to: [4, 16, 9],
      faces: {
        north: ['Yy', 'qO', 'OK', 'FP'], south: ['Yy', 'qO', 'OK', 'FP'],
        east:  ['Yy', 'qO', 'OK', 'FP'], west:  ['Yy', 'qO', 'OK', 'FP'],
        up: ['Yy', 'yU'], down: ['PP', 'pp']
      }
    },
    {
      name: 'dipole_east',
      from: [12, 12, 7], to: [14, 16, 9],
      faces: {
        north: ['Yy', 'qO', 'OK', 'FP'], south: ['Yy', 'qO', 'OK', 'FP'],
        east:  ['Yy', 'qO', 'OK', 'FP'], west:  ['Yy', 'qO', 'OK', 'FP'],
        up: ['Yy', 'yU'], down: ['PP', 'pp']
      }
    }
  ],
  variantOverrides: {
    andesite_crown: {
      north: ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGd23444432dGZd', 'dzAd12333321dAzd', 'ddaaaddddddaaadd'],
      south: ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGd23444432dGZd', 'dzAd12333321dAzd', 'ddaaaddddddaaadd'],
      east:  ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGd23444432dGZd', 'dzAd12333321dAzd', 'ddaaaddddddaaadd'],
      west:  ['ddattttttttttadd', 'dZTHddddddddHTZd', 'dZGd23444432dGZd', 'dzAd12333321dAzd', 'ddaaaddddddaaadd']
    },
    status_dome: {
      north: ['cOOc', 'd43d'], south: ['cOOc', 'd43d'], east: ['cOOc', 'd43d'], west: ['cOOc', 'd43d'],
      up: ['cOOc', 'O43K', 'O32K', 'cKKc']
    }
  }
};

// FPV Camera Proposal B: Andesite-Slate & Copper Telemetry
const CAMERA_SPEC = {
  atlasSize: 64,
  elements: [
    {
      name: 'rear_bulkhead',
      from: [0, 0, 14], to: [16, 16, 16],
      faces: {
        north: [
          'ddaaaaaaaaaaaadd', 'dZTttttttttttTZd', 'aTHddddddddddHTa', 'aTHdGGGGGGGGdHTa',
          'aTHdGGGGGGGGdHTa', 'aTHdGGGGGGGGdHTa', 'aTHdGGGGGGGGdHTa', 'aTHdGGGGGGGGdHTa',
          'aTHdGGGGGGGGdHTa', 'aTHdGGGGGGGGdHTa', 'aTHdGGGGGGGGdHTa', 'aTHdGGGGGGGGdHTa',
          'aTHdGGGGGGGGdHTa', 'aTHddddddddddHTa', 'dZAAAAAAAAAAAAZd', 'ddaaaaaaaaaaaadd'
        ],
        south: [
          'ddaaaacOOcaaaadd', 'dZTtttckkctttTZd', 'aTHHGGGGGGGGHHTa', 'aTGtddddddddtGTa',
          'aTGtdZZZZZZdtGTa', 'aTGtdZvZZzZdtGTa', 'aTGtdZZZZzZdtGTa', 'aTGtdZZZZzZdtGTa',
          'aTGtdZZZZzZdtGTa', 'aTGtdZzZZzZdtGTa', 'aTGtdZzzzzZdtGTa', 'aTGtddddddddtGTa',
          'aTGGGGGGGGGGGGTa', 'aTHAAAAAAAAAAHTa', 'dZAAAAcCCcAAAAZd', 'ddaaaaccccaaaadd'
        ],
        east: ['dd', 'ZT', 'TH', 'TG', 'TG', 'TG', 'TG', 'TG', 'TG', 'TG', 'TG', 'TG', 'TG', 'HA', 'ZA', 'dd'],
        west: ['dd', 'TZ', 'HT', 'GT', 'GT', 'GT', 'GT', 'GT', 'GT', 'GT', 'GT', 'GT', 'GT', 'AH', 'AZ', 'dd'],
        up: ['dZTtttcOOctttTZd', 'aTGGGGckkcGGGGTa'],
        down: ['aAAAAAcCCcAAAAAa', 'ddaaaaccccaaaadd']
      }
    },
    {
      name: 'slate_body',
      from: [2, 2, 5], to: [14, 14, 14],
      faces: {
        north: Array(12).fill('tHddddddddGa').map((r, idx) => idx === 0 ? 'atttttttttta' : (idx === 11 ? 'aAAAAAAAAAAa' : r)),
        south: Array(12).fill('aGGGGGGGGGGa').map((r, idx) => (idx === 0 || idx === 11) ? 'aaaaaaaaaaaa' : r),
        east: ['aaaaaaaaa', 'aTtttttta', 'aTHHHHHGa', 'aTGcOOcGa', 'aTGcKKcGa', 'aTGPffPGa', 'aTGdzzdGa', 'aTGdbydGa', 'aTGdzzdGa', 'aTGGGGGGa', 'aHAAAAAAa', 'aaaaaaaaa'],
        west: ['aaaaaaaaa', 'aTtttttta', 'aTHHHHHGa', 'aTGcOOcGa', 'aTGcKKcGa', 'aTGPffPGa', 'aTGdzzdGa', 'aTGdybdGa', 'aTGdzzdGa', 'aTGGGGGGa', 'aHAAAAAAa', 'aaaaaaaaa'],
        up: ['aaaaaaaaaaaa', 'aTttttttttTa', 'aTHddddddHTa', 'aTHdzzzzdHTa', 'aTHdzzzzdHTa', 'aTHdzzzzdHTa', 'aTHddddddHTa', 'aHAAAAAAAAHa', 'aaaaaaaaaaaa'],
        down: ['aaaaaaaaaaaa', 'aTGGGGGGGGTa', 'aTGddddddGTa', 'aTGdZZZZdGTa', 'aTGdZddZdGTa', 'aTGdZZZZdGTa', 'aTGddddddGTa', 'aHAAAAAAAAHa', 'aaaaaaaaaaaa']
      }
    },
    {
      name: 'copper_collar',
      from: [3, 3, 2], to: [13, 13, 5],
      faces: {
        north: ['ccqOOOOqcc', 'cYOqOOqOyc', 'qOddddddOk', 'OOdzzzzdOK', 'OOdzddzdOK', 'OOdzddzdOK', 'OOdzzzzdOK', 'kKddddddKC', 'cUKkKKkKuc', 'ccCCCCCCcc'],
        south: Array(10).fill('cCCCCCCCCc').map((r, idx) => (idx === 0 || idx === 9) ? 'cccccccccc' : r),
        east: ['ccc', 'qOq', 'OKO', 'OKO', 'oKo', 'oKo', 'KkK', 'KkK', 'CkC', 'ccc'],
        west: ['ccc', 'qOq', 'OKO', 'OKO', 'oKo', 'oKo', 'KkK', 'KkK', 'CkC', 'ccc'],
        up: ['cOqOOOOqOc', 'cKkkkkkkKc', 'cOqOOOOqOc'],
        down: ['cCCCCCCCCc', 'cKkkkkkkKc', 'cCCCCCCCCc']
      }
    },
    {
      name: 'lens_barrel',
      from: [5, 5, 0], to: [11, 11, 2],
      faces: {
        north: ['dvvvzd', 'v65Xjd', 'v5lLXz', 'zXLLxz', 'zjxXXd', 'dzzzzd'],
        south: Array(6).fill('dddddd'),
        east: ['bd', 'Yv', 'yZ', 'UZ', 'uz', 'bd'],
        west: ['db', 'vY', 'Zy', 'ZU', 'zu', 'db'],
        up: ['dvvvzd', 'bYyyUb'],
        down: ['bBUuBb', 'dzzzzd']
      }
    },
    {
      name: 'top_handle_rail',
      from: [4, 14, 7], to: [12, 16, 12],
      faces: {
        north: ['dcOOOOcd', 'dZdRRdZd'], south: ['dcKKKKcd', 'dZzzzzZd'],
        east: ['dOOOd', 'dZzZd'], west: ['dOOOd', 'dZzZd'],
        up: ['dccOOccd', 'dZqOOqZd', 'dZKOOKZd', 'dZKkkKZd', 'dccccccd'],
        down: Array(5).fill('dddddddd')
      }
    },
    {
      name: 'side_vtx_antenna',
      from: [14, 8, 9], to: [16, 15, 11],
      faces: {
        north: ['Yy', 'qO', 'OK', 'KC', 'FP', 'vZ', 'zd'],
        south: ['Yy', 'qO', 'OK', 'KC', 'FP', 'vZ', 'zd'],
        east:  ['Yy', 'qO', 'OK', 'KC', 'FP', 'vZ', 'zd'],
        west:  ['Yy', 'qO', 'OK', 'KC', 'FP', 'vZ', 'zd'],
        up: ['Yy', 'yU'], down: ['zd', 'dd']
      }
    }
  ],
  variantOverrides: {
    top_handle_rail: { north: ['dcOOOOcd', 'dZd43dZd'] }
  }
};

// FPV Goggles Proposal B: Industrial-Iron Dual-Optic Goggles
const GOGGLES_SPRITE_UNBOUND = [
  '................', '.............o..', '.............P..', '...kkkkkkk...r..',
  '..kdggmmdgk..g..', '..kdm...mdk.cPc.', '..iii...iii.cOc.', '.iSSsfnfSSsicoc.',
  '.iEeLfsfEzLicxc.', '.ieLvfiivLvicXc.', '.iLVvf.fLVvicoc.', '.isFFi.iFFficrc.',
  '..iii...iii.ccc.', '................', '................', '................'
];
const GOGGLES_SPRITE_BOUND = [
  '................', '.............y..', '.............P..', '...kkkkkkk...r..',
  '..kdggmmdgk..g..', '..kdm...mdk.cPc.', '..iii...iii.cOc.', '.iSSsfnfSSsicoc.',
  '.iEeLfQfEzLicQc.', '.ieLvfiivLvicqc.', '.iLVvf.fLVvicoc.', '.isFFi.iFFficrc.',
  '..iii...iii.ccc.', '................', '................', '................'
];

const GOGGLES_WORN_SPEC = {
  atlasSize: 64,
  elements: [
    {
      name: 'barrel_west', from: [3, 6, 1], to: [7, 10, 4],
      faces: {
        north: ['iSSf', 'SEeF', 'FLvf', 'ifFi'], south: ['iiii', 'iIIi', 'iIIi', 'iiii'],
        east: ['SSs', 'FFf', 'fFI', 'iii'], west: ['sSS', 'fFF', 'IFf', 'iii'],
        up: ['iSSf', 'sFFf', 'fFFi'], down: ['ifFi', 'iIIi', 'iiii']
      }
    },
    {
      name: 'barrel_east', from: [9, 6, 1], to: [13, 10, 4],
      faces: {
        north: ['fSSi', 'FEzF', 'fLvi', 'iFfi'], south: ['iiii', 'iIIi', 'iIIi', 'iiii'],
        east: ['sSS', 'fFF', 'IFf', 'iii'], west: ['SSs', 'FFf', 'fFI', 'iii'],
        up: ['fSSi', 'fFFs', 'iFFf'], down: ['iFfi', 'iIIi', 'iiii']
      }
    },
    {
      name: 'bridge_center', from: [7, 8, 2], to: [9, 10, 4],
      faces: { north: ['nS', 'ff'], south: ['II', 'ii'], east: ['FF', 'ii'], west: ['FF', 'ii'], up: ['nS', 'FF'], down: ['ii', 'ii'] }
    },
    {
      name: 'rf_transceiver', from: [2, 7, 4], to: [4, 10, 7],
      faces: {
        north: ['cP', 'cx', 'cr'], south: ['Oc', 'oc', 'rc'],
        east: ['iii', 'III', 'iii'], west: ['POo', 'oxc', 'orc'],
        up: ['PO', 'Oo', 'or'], down: ['rc', 'cc', 'cc']
      }
    },
    {
      name: 'rf_dipole_stub', from: [2, 10, 5], to: [3, 14, 6],
      faces: { north: ['o', 'P', 'r', 'g'], south: ['r', 'o', 'c', 'd'], east: ['r', 'O', 'c', 'd'], west: ['o', 'P', 'r', 'g'], up: ['o'], down: ['d'] }
    },
    {
      name: 'strap_west', from: [3, 8, 7], to: [4, 10, 12],
      faces: { north: ['g', 'd'], south: ['m', 'k'], east: ['ddddd', 'kkkkk'], west: ['ggmmm', 'ddddd'], up: ['g', 'g', 'm', 'm', 'd'], down: ['k', 'k', 'k', 'k', 'k'] }
    },
    {
      name: 'strap_east', from: [12, 8, 4], to: [13, 10, 12],
      faces: { north: ['g', 'd'], south: ['m', 'k'], east: ['gggmmmmm', 'dddddddd'], west: ['dddddddd', 'kkkkkkkk'], up: ['g', 'g', 'g', 'm', 'm', 'm', 'd', 'd'], down: ['k', 'k', 'k', 'k', 'k', 'k', 'k', 'k'] }
    },
    {
      name: 'strap_back', from: [3, 8, 12], to: [13, 10, 13],
      faces: { north: ['dddddddddd', 'kkkkkkkkkk'], south: ['ggmddddmgg', 'dddkkkkddd'], east: ['m', 'd'], west: ['m', 'd'], up: ['ggmddddmgg'], down: ['kkkkkkkkkk'] }
    },
    {
      name: 'back_battery_pack', from: [6, 7, 13], to: [10, 10, 14],
      faces: { north: ['iiii', 'IIII', 'iiii'], south: ['iSSi', 'FOoF', 'iFFi'], east: ['S', 'F', 'i'], west: ['S', 'F', 'i'], up: ['iSSi'], down: ['iiii'] }
    }
  ],
  variantOverrides: {
    bridge_center: { north: ['nS', 'Qf'] },
    rf_transceiver: { north: ['cP', 'cQ', 'cq'], west: ['POo', 'oQc', 'oqc'] },
    rf_dipole_stub: { north: ['y', 'P', 'r', 'g'], south: ['b', 'o', 'c', 'd'], east: ['b', 'O', 'c', 'd'], west: ['y', 'P', 'r', 'g'], up: ['y'] }
  }
};

// ============================================================================
// 3. 1:1 SHELF PACKER, BLOCK MODEL & .BBMODEL GENERATOR
// ============================================================================
function packAtlas(spec, palette, overrides = null) {
  const N = spec.atlasSize;
  const slots = [];
  const regions = new Map();

  for (const el of spec.elements) {
    const [x1, y1, z1] = el.from;
    const [x2, y2, z2] = el.to;
    const dims = {
      north: [x2 - x1, y2 - y1],
      south: [x2 - x1, y2 - y1],
      east: [z2 - z1, y2 - y1],
      west: [z2 - z1, y2 - y1],
      up: [x2 - x1, z2 - z1],
      down: [x2 - x1, z2 - z1]
    };
    for (const faceName of ['north', 'south', 'east', 'west', 'up', 'down']) {
      const baseRows = el.faces[faceName];
      const ovRows = overrides && overrides[el.name] && overrides[el.name][faceName];
      const rows = ovRows || baseRows;
      const [w, h] = dims[faceName];
      if (!rows || rows.length !== h || rows.some(r => r.length !== w)) {
        throw new Error(`Invalid face dims on ${el.name}.${faceName}: expected ${w}x${h}`);
      }
      slots.push({ key: `${el.name}.${faceName}`, w, h, rows });
    }
  }

  // Sort tallest first for compact shelf packing
  slots.sort((a, b) => (b.h - a.h) || (b.w - a.w));
  let x = 0, y = 0, shelfH = 0;
  for (const s of slots) {
    if (x + s.w > N) {
      x = 0;
      y += shelfH;
      shelfH = 0;
    }
    if (y + s.h > N) {
      throw new Error(`Atlas ${N}x${N} overflow at ${s.key} (${s.w}x${s.h})`);
    }
    regions.set(s.key, { px: x, py: y, w: s.w, h: s.h, rows: s.rows });
    x += s.w;
    if (s.h > shelfH) shelfH = s.h;
  }

  const rgba = Buffer.alloc(N * N * 4);
  for (const reg of regions.values()) {
    for (let r = 0; r < reg.h; r++) {
      for (let c = 0; c < reg.w; c++) {
        const ch = reg.rows[r][c];
        if (!(ch in palette)) throw new Error(`Unknown palette char '${ch}'`);
        setPixel(rgba, N, reg.px + c, reg.py + r, hexToRgba(palette[ch]));
      }
    }
  }
  return { png: encodePng(N, N, rgba), regions, atlasSize: N };
}

function buildMinecraftModelJson(spec, regions, textureId, parent = 'minecraft:block/block', display = null) {
  const N = spec.atlasSize;
  const uvScale = 16 / N;
  const model = {
    parent,
    texture_size: [N, N],
    textures: {
      '0': textureId,
      particle: textureId
    },
    elements: spec.elements.map(el => {
      const faces = {};
      for (const faceName of ['north', 'east', 'south', 'west', 'up', 'down']) {
        const reg = regions.get(`${el.name}.${faceName}`);
        faces[faceName] = {
          uv: [
            reg.px * uvScale,
            reg.py * uvScale,
            (reg.px + reg.w) * uvScale,
            (reg.py + reg.h) * uvScale
          ],
          texture: '#0'
        };
      }
      return {
        name: el.name,
        from: el.from,
        to: el.to,
        faces
      };
    })
  };
  if (display) model.display = display;
  return JSON.stringify(model, null, 2) + '\n';
}

function buildBbModelJson(name, spec, regions, pngBuffer) {
  const N = spec.atlasSize;
  const elements = [];
  const outliner = [];
  for (const el of spec.elements) {
    const uuid = crypto.randomUUID();
    const faces = {};
    for (const faceName of ['north', 'east', 'south', 'west', 'up', 'down']) {
      const reg = regions.get(`${el.name}.${faceName}`);
      faces[faceName] = {
        uv: [reg.px, reg.py, reg.px + reg.w, reg.py + reg.h],
        texture: 0
      };
    }
    elements.push({
      name: el.name,
      box_uv: false,
      rescale: false,
      locked: false,
      from: el.from,
      to: el.to,
      autouv: 0,
      color: 0,
      origin: [8, 8, 8],
      faces,
      type: 'cube',
      uuid
    });
    outliner.push(uuid);
  }
  return JSON.stringify({
    meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
    name,
    model_identifier: name,
    visible_box: [1, 1, 0],
    variable_placeholders: '',
    variable_placeholder_buttons: [],
    timeline_setups: [],
    unhandled_root_fields: {},
    resolution: { width: N, height: N },
    elements,
    outliner,
    textures: [{
      path: `${name}.png`,
      name: `${name}.png`,
      folder: 'block',
      namespace: 'create_rc',
      id: '0',
      particle: true,
      render_mode: 'default',
      render_sides: 'auto',
      frame_time: 1,
      frame_order_type: 'loop',
      frame_order: '',
      frame_interpolated: false,
      visible: true,
      internal: true,
      saved: true,
      uuid: crypto.randomUUID(),
      source: `data:image/png;base64,${pngBuffer.toString('base64')}`
    }]
  }, null, 2) + '\n';
}

// ============================================================================
// 4. 16x16 ITEM SPRITES, 64x16 GUI ICON ATLAS & 512x512 MOD ICON
// ============================================================================
function renderSprite16Png(rows, palette) {
  const rgba = Buffer.alloc(16 * 16 * 4);
  for (let y = 0; y < 16; y++) {
    for (let x = 0; x < 16; x++) {
      const ch = rows[y][x];
      if (!(ch in palette)) throw new Error(`Unknown sprite char '${ch}'`);
      setPixel(rgba, 16, x, y, hexToRgba(palette[ch]));
    }
  }
  return encodePng(16, 16, rgba);
}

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
// 5. WAV SYNTHESIZER + FFMPEG VORBIS .OGG ENCODER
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
// 6. RUN PIPELINE
// ============================================================================
function main() {
  // 1) RCU
  const rcuBase = packAtlas(RCU_SPEC, BLOCK_PALETTE);
  const rcuPowered = packAtlas(RCU_SPEC, BLOCK_PALETTE, RCU_SPEC.variantOverrides);
  writeFileEnsure(path.join(ASSETS, 'textures/block/remote_control_unit.png'), rcuBase.png);
  writeFileEnsure(path.join(ASSETS, 'textures/block/remote_control_unit_powered.png'), rcuPowered.png);
  // The two dipoles are not part of the block: RcuAntennaRenderer draws them, so they can sink into the crown
  // while an upgrade is installed. The item keeps the whole RCU.
  const isDipole = el => el.name.startsWith('dipole_');
  const rcuBody = { ...RCU_SPEC, elements: RCU_SPEC.elements.filter(el => !isDipole(el)) };
  const rcuDipoles = { ...RCU_SPEC, elements: RCU_SPEC.elements.filter(isDipole) };
  writeFileEnsure(path.join(ASSETS, 'models/block/remote_control_unit.json'),
    buildMinecraftModelJson(rcuBody, rcuBase.regions, 'create_rc:block/remote_control_unit'));
  writeFileEnsure(path.join(ASSETS, 'models/block/remote_control_unit_powered.json'),
    buildMinecraftModelJson(rcuBody, rcuPowered.regions, 'create_rc:block/remote_control_unit_powered'));
  writeFileEnsure(path.join(ASSETS, 'models/block/rcu_dipoles.json'),
    buildMinecraftModelJson(rcuDipoles, rcuBase.regions, 'create_rc:block/remote_control_unit'));
  writeFileEnsure(path.join(ASSETS, 'models/block/remote_control_unit_full.json'),
    buildMinecraftModelJson(RCU_SPEC, rcuBase.regions, 'create_rc:block/remote_control_unit'));
  writeFileEnsure(path.join(ASSETS, 'models/item/remote_control_unit.json'),
    JSON.stringify({ parent: 'create_rc:block/remote_control_unit_full' }, null, 2) + '\n');
  writeFileEnsure(path.join(ASSETS, 'blockstates/remote_control_unit.json'),
    JSON.stringify({
      multipart: [
        { when: { powered: 'false' }, apply: { model: 'create_rc:block/remote_control_unit' } },
        { when: { powered: 'true' }, apply: { model: 'create_rc:block/remote_control_unit_powered' } },
        { when: { gps: 'true' }, apply: { model: 'create_rc:block/rcu_gps' } }
      ]
    }, null, 2) + '\n');
  writeFileEnsure(path.join(BB_DIR, 'remote-control-unit/remote_control_unit.bbmodel'),
    buildBbModelJson('remote_control_unit', RCU_SPEC, rcuBase.regions, rcuBase.png));

  // 2) FPV Camera
  const camBase = packAtlas(CAMERA_SPEC, BLOCK_PALETTE);
  const camObs = packAtlas(CAMERA_SPEC, BLOCK_PALETTE, CAMERA_SPEC.variantOverrides);
  writeFileEnsure(path.join(ASSETS, 'textures/block/fpv_camera.png'), camBase.png);
  writeFileEnsure(path.join(ASSETS, 'textures/block/fpv_camera_observing.png'), camObs.png);
  writeFileEnsure(path.join(ASSETS, 'models/block/fpv_camera.json'),
    buildMinecraftModelJson(CAMERA_SPEC, camBase.regions, 'create_rc:block/fpv_camera'));
  writeFileEnsure(path.join(ASSETS, 'models/block/fpv_camera_observing.json'),
    buildMinecraftModelJson(CAMERA_SPEC, camObs.regions, 'create_rc:block/fpv_camera_observing'));
  writeFileEnsure(path.join(ASSETS, 'models/item/fpv_camera.json'),
    JSON.stringify({
      parent: 'create_rc:block/fpv_camera',
      display: {
        gui: { rotation: [30, 135, 0], translation: [0, 0, 0], scale: [0.625, 0.625, 0.625] }
      }
    }, null, 2) + '\n');
  const camRot = {
    north: {},
    east: { y: 90 },
    south: { y: 180 },
    west: { y: 270 },
    up: { x: 270 },
    down: { x: 90 }
  };
  const camVariants = {};
  for (const [dir, rot] of Object.entries(camRot)) {
    camVariants[`facing=${dir},observing=false`] = { model: 'create_rc:block/fpv_camera', ...rot };
    camVariants[`facing=${dir},observing=true`] = { model: 'create_rc:block/fpv_camera_observing', ...rot };
  }
  writeFileEnsure(path.join(ASSETS, 'blockstates/fpv_camera.json'),
    JSON.stringify({ variants: camVariants }, null, 2) + '\n');
  writeFileEnsure(path.join(BB_DIR, 'fpv-camera/fpv_camera.bbmodel'),
    buildBbModelJson('fpv_camera', CAMERA_SPEC, camBase.regions, camBase.png));

  // 3) FPV Goggles (16x16 item + 64x64 worn 3D)
  writeFileEnsure(path.join(ASSETS, 'textures/item/fpv_goggles.png'),
    renderSprite16Png(GOGGLES_SPRITE_UNBOUND, GOGGLES_PALETTE));
  writeFileEnsure(path.join(ASSETS, 'textures/item/fpv_goggles_bound.png'),
    renderSprite16Png(GOGGLES_SPRITE_BOUND, GOGGLES_PALETTE));
  writeFileEnsure(path.join(ASSETS, 'models/item/fpv_goggles.json'),
    JSON.stringify({
      parent: 'minecraft:item/generated',
      textures: { layer0: 'create_rc:item/fpv_goggles' },
      overrides: [{ predicate: { 'create_rc:bound': 1 }, model: 'create_rc:item/fpv_goggles_bound' }]
    }, null, 2) + '\n');
  writeFileEnsure(path.join(ASSETS, 'models/item/fpv_goggles_bound.json'),
    JSON.stringify({
      parent: 'minecraft:item/generated',
      textures: { layer0: 'create_rc:item/fpv_goggles_bound' }
    }, null, 2) + '\n');

  const wornBase = packAtlas(GOGGLES_WORN_SPEC, GOGGLES_PALETTE);
  const wornBound = packAtlas(GOGGLES_WORN_SPEC, GOGGLES_PALETTE, GOGGLES_WORN_SPEC.variantOverrides);
  writeFileEnsure(path.join(ASSETS, 'textures/item/fpv_goggles_worn.png'), wornBase.png);
  writeFileEnsure(path.join(ASSETS, 'textures/item/fpv_goggles_worn_bound.png'), wornBound.png);
  writeFileEnsure(path.join(ASSETS, 'models/item/fpv_goggles_worn.json'),
    buildMinecraftModelJson(GOGGLES_WORN_SPEC, wornBase.regions, 'create_rc:item/fpv_goggles_worn', 'minecraft:block/block'));
  writeFileEnsure(path.join(ASSETS, 'models/item/fpv_goggles_worn_bound.json'),
    buildMinecraftModelJson(GOGGLES_WORN_SPEC, wornBound.regions, 'create_rc:item/fpv_goggles_worn_bound', 'minecraft:block/block'));
  writeFileEnsure(path.join(BB_DIR, 'fpv-goggles/fpv_goggles_worn.bbmodel'),
    buildBbModelJson('fpv_goggles_worn', GOGGLES_WORN_SPEC, wornBase.regions, wornBase.png));

  // 4) GUI icons (64x16) & Mod icon (512x512)
  writeFileEnsure(path.join(ASSETS, 'textures/gui/rc_icons.png'), generateGuiIconsPng());
  writeFileEnsure(path.join(ASSETS, 'icon.png'), generateModIconPng());

  // 5) Sounds (.ogg + sounds.json)
  generateSounds();

  console.log('Generated all Create: RC assets successfully.');
}

// node blockbench/generate-assets.mjs --sounds regenerates only the sounds.
if (process.argv.includes('--sounds')) {
  generateSounds();
} else {
  main();
}
