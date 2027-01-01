import React from 'react';
import { Sequence, interpolate, spring, useCurrentFrame } from 'remotion';
import { Caption } from '../data/scenes';
import { FPS, SAFE, WIDTH, frames } from '../video';

/** Below the distance of the HUD, which is in the top third of the picture. */
const TOP = 640;
const SIZE = 104;

const Line: React.FC<{ text: string }> = ({ text }) => {
  const enters = spring({ frame: useCurrentFrame(), fps: FPS, config: { damping: 14, stiffness: 220, mass: 0.6 } });
  return (
    <div
      style={{
        position: 'absolute',
        top: TOP,
        left: SAFE.right / 2,
        width: WIDTH - SAFE.right,
        textAlign: 'center',
        fontSize: SIZE,
        fontWeight: 900,
        lineHeight: 1.05,
        color: 'white',
        textShadow: '0 6px 0 rgba(0, 0, 0, 0.55), 0 0 40px rgba(0, 0, 0, 0.6)',
        opacity: Math.min(1, enters),
        transform: `scale(${interpolate(enters, [0, 1], [1.25, 1])})`,
      }}
    >
      {text}
    </div>
  );
};

export const Captions: React.FC<{ captions: Caption[] }> = ({ captions }) =>
  captions.map(({ text, from, to }) => (
    <Sequence key={text} name={text} from={frames(from)} durationInFrames={frames(to) - frames(from)}>
      <Line text={text} />
    </Sequence>
  ));
