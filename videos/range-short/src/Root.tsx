import React from 'react';
import { Composition } from 'remotion';
import { Short } from './components/Short';
import { SHORT_FRAMES } from './data/scenes';
import { FPS, HEIGHT, WIDTH } from './video';

const size = { durationInFrames: SHORT_FRAMES, fps: FPS, width: WIDTH, height: HEIGHT };

export const Root: React.FC = () => (
  <>
    <Composition id="Short" component={Short} defaultProps={{ guides: false }} {...size} />
    <Composition id="Draft" component={Short} defaultProps={{ guides: true }} {...size} />
  </>
);
