import '@fontsource/montserrat/700.css';
import '@fontsource/montserrat/900.css';
import React from 'react';
import { AbsoluteFill, Audio, Sequence, interpolate, staticFile } from 'remotion';
import { TIMELINE } from '../data/scenes';
import { has } from '../files';
import { Captions } from './Captions';
import { EndTitle } from './EndTitle';
import { Footage } from './Footage';
import { Guides } from './Guides';
import { Static } from './Static';

const TRACK = 'music/track.mp3';

/** One track for the whole video. The scenes open and close it, so it always comes back further into the song. */
const musicVolume = (frame: number) => {
  const scene = TIMELINE.findLast(({ from }) => from <= frame);
  return scene ? interpolate(frame, [scene.from, scene.from + scene.length - 1], scene.music) : 0;
};

export const Short: React.FC<{ guides: boolean }> = ({ guides }) => (
  <AbsoluteFill style={{ backgroundColor: 'black', fontFamily: 'Montserrat' }}>
    {TIMELINE.map(({ id, from, length, shots, captions, noise }) => (
      <Sequence key={id} name={id} from={from} durationInFrames={length}>
        {shots.length ? <Footage shots={shots} scene={id} /> : <EndTitle />}
        {captions && <Captions captions={captions} />}
        {noise && <Static noise={noise} length={length} />}
      </Sequence>
    ))}
    {has(TRACK) && <Audio src={staticFile(TRACK)} volume={musicVolume} />}
    {guides && <Guides />}
  </AbsoluteFill>
);
