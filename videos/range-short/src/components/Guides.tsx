import React from 'react';
import { AbsoluteFill, useCurrentFrame } from 'remotion';
import { TIMELINE } from '../data/scenes';
import { FPS, HEIGHT, SAFE } from '../video';

const covered = { position: 'absolute', background: 'rgba(255, 60, 60, 0.22)' } as const;

/** For the Draft only: the time, and what the app covers. */
export const Guides: React.FC = () => {
  const frame = useCurrentFrame();
  const scene = TIMELINE.findLast(({ from }) => from <= frame);
  return (
    <AbsoluteFill>
      <div style={{ ...covered, top: 0, left: 0, right: 0, height: SAFE.top }} />
      <div style={{ ...covered, bottom: 0, left: 0, right: 0, height: SAFE.bottom }} />
      <div style={{ ...covered, top: HEIGHT / 2, bottom: SAFE.bottom, right: 0, width: SAFE.right }} />
      <div style={{ position: 'absolute', top: 60, left: 40, fontSize: 40, fontWeight: 700, color: 'white' }}>
        {(frame / FPS).toFixed(2)} s · {scene?.id}
      </div>
    </AbsoluteFill>
  );
};
