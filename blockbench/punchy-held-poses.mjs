#!/usr/bin/env node
// Solves how Punchy! holds our items in first person and writes src/main/resources/assets/punchy/compat/create_rc.json.
//
// Punchy! places an item in the frame of its own arm, so an item whose display transform was made for vanilla's hand
// comes out sideways. Here each item gets the pose it should have in front of the camera, and the script solves the
// compat pose that gives it. The two measured constants below were read in game through the public PunchyApi
// (armMatrix and itemMatrix, Punchy! 3.2c): ARM is the right arm at rest, GRIP the item's root on that arm. A compat pose
// turns the item about TURN and moves it along its own turned axes:
//   itemRoot = ARM * GRIP * T(TURN) * R(rot) * T(-TURN) * T(off)
// The left hand is the mirror of the right one (offX, rotY and rotZ change sign), as Punchy!'s wiki says.
//
// The items are drawn with their firstperson display (assets/create_rc/punchy_rules/held.json asks for it). Keep the
// transmitter's pose in step with TransmitterRig.viewInPunchyHand, where the equip animation starts;
// PunchyHeldPosesTest checks it, and the goggles' with GogglesHold.viewInPunchyHand.
// node blockbench/punchy-held-poses.mjs
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';

const RES = path.join(path.dirname(fileURLToPath(import.meta.url)), '../src/main/resources/assets');
const rad = d => d * Math.PI / 180, deg = a => a * 180 / Math.PI;

/* 4x4 matrices as rows. */
const mul = (...ms) => ms.reduce((A, B) => A.map(row => [0, 1, 2, 3].map(j => row.reduce((s, a, k) => s + a * B[k][j], 0))));
const T = (x, y, z) => [[1, 0, 0, x], [0, 1, 0, y], [0, 0, 1, z], [0, 0, 0, 1]];
const S = s => [[s, 0, 0, 0], [0, s, 0, 0], [0, 0, s, 0], [0, 0, 0, 1]];
const Rx = d => { const c = Math.cos(rad(d)), s = Math.sin(rad(d)); return [[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]]; };
const Ry = d => { const c = Math.cos(rad(d)), s = Math.sin(rad(d)); return [[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]]; };
const Rz = d => { const c = Math.cos(rad(d)), s = Math.sin(rad(d)); return [[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]; };
const at = (M, p) => M.slice(0, 3).map(r => r[0] * p[0] + r[1] * p[1] + r[2] * p[2] + r[3]);
/** Inverse of a rotation, uniform scale and translation. */
function inverse(M) {
    const s2 = M[0][0] ** 2 + M[1][0] ** 2 + M[2][0] ** 2;
    const R = [0, 1, 2].map(i => [0, 1, 2].map(j => M[j][i] / s2));
    const t = R.map(r => -(r[0] * M[0][3] + r[1] * M[1][3] + r[2] * M[2][3]));
    return [...R.map((r, i) => [...r, t[i]]), [0, 0, 0, 1]];
}

const ARM = [
    [0.9826, 0.0836, -0.1660, 0.6875],
    [-0.1491, -0.1793, -0.9724, -0.7188],
    [-0.1111, 0.9802, -0.1637, -0.4436],
    [0, 0, 0, 1]];
const GRIP = [[1, 0, 0, 0.0225], [0, 0, 1, -0.645], [0, -1, 0, -0.095], [0, 0, 0, 1]];
const TURN = [0, -0.11, 0.13];

/** The model's display transform for the right hand, from the item's root to the model's own 0..1 cube. */
function display(d) {
    const [rx, ry, rz] = d.rotation ?? [0, 0, 0], [tx, ty, tz] = d.translation ?? [0, 0, 0];
    return mul(T(tx / 16, ty / 16, tz / 16), Rx(rx), Ry(ry), Rz(rz), S((d.scale ?? [1])[0]), T(-0.5, -0.5, -0.5));
}

/** The compat pose that puts a model with this display where {@code view} says (model cube to camera). */
function solve(shown, view) {
    const M = mul(inverse(mul(ARM, GRIP)), view, inverse(shown));
    const rot = [deg(Math.atan2(-M[1][2], M[2][2])), deg(Math.asin(Math.max(-1, Math.min(1, M[0][2])))), deg(Math.atan2(-M[0][1], M[0][0]))];
    const back = inverse(mul(Rx(rot[0]), Ry(rot[1]), Rz(rot[2])));
    const off = at(back, [0, 1, 2].map(i => M[i][3] - TURN[i])).map((v, i) => v + TURN[i]);
    const round = v => +v.toFixed(3) + 0;
    const pose = (side) => ({scale: 1, offX: round(side * off[0]), offY: round(off[1]), offZ: round(off[2]),
        rotX: round(rot[0]), rotY: round(side * rot[1]), rotZ: round(side * rot[2])});
    return {right: pose(1), left: pose(-1)};
}

const readDisplay = (file) => JSON.parse(fs.readFileSync(path.join(RES, 'create_rc/models', file))).display.firstperson_righthand;

/* The transmitters: TransmitterRig.viewInPunchyHand, the grip in the palm (TransmitterShape.handGrip and InHand). */
const VIEW_SCALE = 0.55 * 0.9375 / 16;
const HAND = [0.59, -0.57, -0.98], PIVOT = [8, 6, 6];
const HELD = {
    basic: {grip: [15.5, 2, 8], pitch: 40, yaw: -18},
    intermediate: {grip: [16.5, 2, 8], pitch: 40, yaw: -18},
    // A case, by its handle: it hangs below the hand, so Punchy!'s arm is raised to keep it in view (PUNCHY_CASE_LIFT).
    advanced: {grip: [8, 3.5, -0.5], pitch: 95, yaw: -58, lift: 0.33},
};
function transmitterView({grip, pitch, yaw}) {
    const turned = mul(Ry(yaw), Rx(pitch), S(VIEW_SCALE), T(...PIVOT.map(v => -v)));
    const held = at(turned, grip);
    return mul(T(...HAND.map((v, i) => v - held[i])), turned, S(16));
}

/* The goggles: GogglesHold.viewInPunchyHand, turned as in vanilla's hand, the frame in the palm. */
const GOGGLES = {grip: [13.5, 8, 2.5], lift: 0.2, shown: readDisplay('item/fpv_goggles_worn_full.json')};
function gogglesView({grip, shown}) {
    const turned = mul(Rx(shown.rotation[0]), Ry(shown.rotation[1]), Rz(shown.rotation[2]), S(shown.scale[0]));
    const held = at(turned, grip.map(v => v / 16));
    return mul(T(...HAND.map((v, i) => v + (i === 1 ? GOGGLES.lift : 0) - held[i])), turned);
}

/* The Label Gun: turned as in vanilla's hand, its grip in the palm. */
const GUN = {grip: [8, 4, 11], shown: readDisplay('item/label_gun_held.json')};
function gunView({grip, shown}) {
    const turned = mul(Rx(shown.rotation[0]), Ry(shown.rotation[1]), Rz(shown.rotation[2]), S(shown.scale[0]));
    const held = at(turned, grip.map(v => v / 16));
    return mul(T(...HAND.map((v, i) => v - held[i])), turned);
}

/* The blocks: upright on the hand, turned a little towards the middle of the screen. */
const BLOCK_DISPLAY = {rotation: [0, 45, 0], translation: [0, 0, 0], scale: [0.4]};   // minecraft:block/block
const blockView = (centre, yaw) => mul(T(...centre), Rx(8), Ry(yaw), S(0.4), T(-0.5, -0.5, -0.5));

/** Punchy!'s arm, and the item with it, this much higher in camera space; its offY points down. */
const raised = lift => Object.fromEntries(['right', 'left'].map(side =>
    [side, {scale: 1, offX: 0, offY: -lift, offZ: 0, rotX: 0, rotY: 0, rotZ: 0}]));

const items = {};
for (const [tier, held] of Object.entries(HELD)) {
    const pose = solve(display(readDisplay(`item/${tier}_controller/full.json`)), transmitterView(held));
    items[`create_rc:${tier}_controller`] = {kind: 'INGREDIENT', transforms: pose,
        ...(held.lift ? {armKind: 'INGREDIENT', armTransforms: raised(held.lift)} : {})};
}
// The arm is raised with them, so the pose is solved as if neither was.
items['create_rc:fpv_goggles'] = {kind: 'INGREDIENT', transforms: solve(display(GOGGLES.shown), mul(T(0, -GOGGLES.lift, 0), gogglesView(GOGGLES))),
    armKind: 'INGREDIENT', armTransforms: raised(GOGGLES.lift)};
items['create_rc:label_gun'] = {kind: 'INGREDIENT', transforms: solve(display(GUN.shown), gunView(GUN))};
for (const block of ['remote_control_unit', 'fpv_camera']) {
    items[`create_rc:${block}`] = {kind: 'BLOCK', transforms: solve(display(BLOCK_DISPLAY), blockView([0.55, -0.4, -1.04], 28))};
}

const out = path.join(RES, 'punchy/compat/create_rc.json');
fs.mkdirSync(path.dirname(out), {recursive: true});
fs.writeFileSync(out, JSON.stringify({itemSpecific: items}, null, 2) + '\n');
console.log(JSON.stringify(items, null, 1));
