import React, { useLayoutEffect, useRef } from 'react';
import { AbsoluteFill, Audio, Sequence, interpolate, random, staticFile, useCurrentFrame } from 'remotion';
import { Scene } from '../data/scenes';
import { frames } from '../video';

const COLUMNS = 135;
const ROWS = 240;
/** The picture of the static changes this many times slower than the video. */
const HOLD = 2;
const clamp = { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' } as const;

/** Grey static that covers `amount` of the picture. The same frame always draws the same static. */
const Noise: React.FC<{ amount: number }> = ({ amount }) => {
  const canvas = useRef<HTMLCanvasElement>(null);
  const picture = Math.floor(useCurrentFrame() / HOLD);
  useLayoutEffect(() => {
    const context = canvas.current?.getContext('2d');
    if (!context) return;
    const image = context.createImageData(COLUMNS, ROWS);
    let state = Math.floor(random(`static-${picture}`) * 0xffffffff) || 1;
    const next = () => {
      state ^= state << 13;
      state ^= state >>> 17;
      state ^= state << 5;
      return (state >>> 0) / 0xffffffff;
    };
    for (let i = 0; i < image.data.length; i += 4) {
      const grey = 30 + next() * 200;
      image.data[i] = image.data[i + 1] = image.data[i + 2] = grey;
      image.data[i + 3] = next() < amount ? 255 : 0;
    }
    context.putImageData(image, 0, 0);
  }, [picture, amount]);
  return <canvas ref={canvas} width={COLUMNS} height={ROWS} style={{ width: '100%', height: '100%', imageRendering: 'pixelated' }} />;
};

/** The static that joins the scenes, with its hiss. */
export const Static: React.FC<{ noise: NonNullable<Scene['noise']>; length: number }> = ({ noise, length }) => {
  const frame = useCurrentFrame();
  const enters = frames(noise.in ?? 0);
  const leaves = frames(noise.out ?? 0);
  const coming = enters ? interpolate(frame, [0, enters], [1, 0], clamp) : 0;
  const going = leaves ? interpolate(frame, [length - leaves, length - 1], [0, 1], clamp) ** 2 : 0;
  const amount = Math.max(coming, going);
  return (
    <>
      {amount > 0 && (
        <AbsoluteFill>
          <Noise amount={amount} />
        </AbsoluteFill>
      )}
      {enters > 0 && (
        <Sequence name="Hiss in" durationInFrames={enters}>
          <Audio src={staticFile('sfx/static.wav')} volume={(now) => 0.5 * interpolate(now, [0, enters], [1, 0], clamp)} />
        </Sequence>
      )}
      {leaves > 0 && (
        <Sequence name="Hiss out" from={length - leaves} durationInFrames={leaves}>
          <Audio src={staticFile('sfx/static.wav')} volume={(now) => 0.5 * interpolate(now, [0, leaves - 1], [0, 1], clamp) ** 2} />
        </Sequence>
      )}
    </>
  );
};
