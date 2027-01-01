import React from 'react';
import { AbsoluteFill, Img, interpolate, spring, staticFile, useCurrentFrame } from 'remotion';
import { FPS } from '../video';

/** The logo comes out of the static, and the name and the place to download come after it. */
export const EndTitle: React.FC = () => {
  const frame = useCurrentFrame();
  const enters = (at: number) => spring({ frame: frame - at, fps: FPS, config: { damping: 15, stiffness: 160, mass: 0.8 } });
  const rise = (at: number) => ({ opacity: Math.min(1, enters(at)), transform: `translateY(${interpolate(enters(at), [0, 1], [60, 0])}px)` });
  return (
    <AbsoluteFill style={{ background: 'radial-gradient(circle at 50% 38%, #46534f, #171c1b 70%)', alignItems: 'center', color: '#ece2cd' }}>
      <Img src={staticFile('brand/logo.png')} style={{ width: 640, marginTop: 330, transform: `scale(${interpolate(enters(0), [0, 1], [1.3, 1])})` }} />
      <div style={{ fontSize: 128, fontWeight: 900, marginTop: 40, ...rise(12) }}>Create: RC</div>
      <div style={{ fontSize: 46, fontWeight: 700, marginTop: 24, color: '#ffeb8b', ...rise(24) }}>Available now on CurseForge</div>
    </AbsoluteFill>
  );
};
