import React from 'react';
import { AbsoluteFill, OffthreadVideo, Sequence, staticFile } from 'remotion';
import { Shot } from '../data/scenes';
import { has } from '../files';
import { frames } from '../video';

const Placeholder: React.FC<{ shot: Shot; scene: string }> = ({ shot, scene }) => (
  <AbsoluteFill style={{ background: 'linear-gradient(#33413f, #1b2221)', color: '#ece2cd', padding: '0 110px', justifyContent: 'center', gap: 28 }}>
    <div style={{ fontSize: 34, fontWeight: 700, color: '#ffeb8b' }}>{scene}</div>
    <div style={{ fontSize: 52, fontWeight: 700, lineHeight: 1.2 }}>{shot.brief}</div>
    <div style={{ fontSize: 32, opacity: 0.7 }}>{shot.take}.mp4 · {shot.seconds} s</div>
  </AbsoluteFill>
);

/** The shots of a scene, one after the other. The short is a vertical window over each recording. */
export const Footage: React.FC<{ shots: Shot[]; scene: string }> = ({ shots, scene }) => {
  let at = 0;
  return shots.map((shot) => {
    const from = frames(at);
    at += shot.seconds;
    const file = `footage/${shot.take}.mp4`;
    return (
      <Sequence key={shot.take} name={shot.take} from={from} durationInFrames={frames(at) - from}>
        {has(file) ? (
          <OffthreadVideo
            src={staticFile(file)}
            trimBefore={frames(shot.start ?? 0)}
            playbackRate={shot.speed ?? 1}
            volume={shot.volume ?? 1}
            style={{ width: '100%', height: '100%', objectFit: 'cover', objectPosition: `${(shot.focus ?? 0.5) * 100}% 50%` }}
          />
        ) : (
          <Placeholder shot={shot} scene={scene} />
        )}
      </Sequence>
    );
  });
};
