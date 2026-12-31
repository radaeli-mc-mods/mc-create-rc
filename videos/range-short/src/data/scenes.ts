import { FPS, frames } from '../video';

/** A piece of a recording: public/footage/<take>.mp4, made by `npm run clips`. */
export type Shot = {
  take: string;
  /** Length in the short, in seconds. The shots of a scene add up to its length. */
  seconds: number;
  /** Where it starts in the recording, in seconds. */
  start?: number;
  speed?: number;
  /** What stays in the middle of the vertical window, from 0 (left) to 1 (right). */
  focus?: number;
  /** Volume of the sound of the game. */
  volume?: number;
  /** What to record. It is on the screen until the recording is there. */
  brief: string;
};

export type Caption = { text: string; from: number; to: number };

export type Scene = {
  id: string;
  shots: Shot[];
  captions?: Caption[];
  /** Static over the picture, in seconds: it comes `in` from full and goes `out` to full. */
  noise?: { in?: number; out?: number };
  /** Volume of the track, at the start and at the end of the scene. */
  music: [number, number];
};

export const SCENES: Scene[] = [
  {
    id: '1 Copper',
    shots: [{ take: 'copper-loss', seconds: 4, brief: 'FPV low between trees, from 300 blocks to NO SIGNAL' }],
    captions: [
      { text: 'How far can it go?', from: 0.2, to: 2 },
      { text: '512 blocks', from: 2.3, to: 4 },
    ],
    noise: { in: 0.25, out: 0.5 },
    music: [0, 0],
  },
  {
    id: '2 Brass Antenna',
    shots: [
      { take: 'goggles-up', seconds: 1.4, brief: 'Y: the goggles go up. The pilot stands on the lawn' },
      { take: 'antenna-brass', seconds: 1.1, brief: 'The Brass Antenna goes into the RCU' },
    ],
    music: [0, 0],
  },
  {
    id: '3 Brass',
    shots: [
      { take: 'brass-clear', seconds: 2.2, brief: 'FPV over a river or a canyon, under 1,400 blocks' },
      { take: 'brass-loss', seconds: 1.8, brief: 'The last seconds before 2,048 blocks' },
    ],
    captions: [{ text: '2,048 blocks', from: 0.3, to: 4 }],
    noise: { out: 0.5 },
    music: [0.45, 0.45],
  },
  {
    id: '4 Dish Antenna',
    shots: [{ take: 'antenna-dish', seconds: 1, brief: 'The Dish Antenna goes in and turns to the player' }],
    music: [0, 0],
  },
  {
    id: '5 Dish',
    shots: [
      { take: 'dish-clear', seconds: 2, brief: 'FPV over snow or a desert, under 2,800 blocks' },
      { take: 'dish-loss', seconds: 1.5, brief: 'The last seconds before 4,096 blocks' },
    ],
    captions: [{ text: '4,096 blocks', from: 0.3, to: 3.5 }],
    noise: { out: 0.5 },
    music: [0.6, 0.6],
  },
  {
    id: '6 Ender Antenna',
    shots: [{ take: 'antenna-ender', seconds: 1, brief: 'The Ender Antenna goes in. Its crystal floats' }],
    music: [0, 0],
  },
  {
    id: '7 No limit',
    shots: [{ take: 'ender-pass', seconds: 5, brief: 'FPV over the clouds: 4,096 goes by, nothing fails, and the plane dives' }],
    captions: [{ text: 'No limit.', from: 2.5, to: 5 }],
    music: [0.15, 0.8],
  },
  {
    id: '8 Way home',
    shots: [
      { take: 'way-home', seconds: 2, speed: 8, volume: 0, brief: 'FPV home in a straight line. The distance falls to 0' },
      { take: 'finds-pilot', seconds: 2.5, brief: 'FPV: the pilot on the lawn, in goggles, with a villager. The plane dives at them' },
    ],
    music: [0.8, 0],
  },
  {
    id: '9 Flyby',
    shots: [{ take: 'flyby', seconds: 2, brief: 'Y: the goggles go up and the plane fills the screen' }],
    noise: { out: 0.4 },
    music: [0, 0],
  },
  { id: '10 Title', shots: [], noise: { in: 0.3, out: 0.3 }, music: [0.8, 0.5] },
];

/** The title has no shot, so its length is here. */
export const TITLE_SECONDS = 2.5;

const lengthOf = (scene: Scene) => (scene.shots.length ? frames(scene.shots.reduce((sum, shot) => sum + shot.seconds, 0)) : frames(TITLE_SECONDS));

/** The scenes with their place in the video, in frames. */
export const TIMELINE = SCENES.reduce<(Scene & { from: number; length: number })[]>((all, scene) => {
  const last = all[all.length - 1];
  return [...all, { ...scene, from: last ? last.from + last.length : 0, length: lengthOf(scene) }];
}, []);

const end = TIMELINE[TIMELINE.length - 1];
export const SHORT_FRAMES = end.from + end.length;
export const SHORT_SECONDS = SHORT_FRAMES / FPS;
