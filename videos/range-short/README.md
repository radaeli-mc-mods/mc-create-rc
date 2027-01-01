# Range Short

The release short of Create: RC, *How far can it go?*, in Remotion: vertical, 1080 x 1920, 60 fps, 30 s. It needs Node.js, and FFmpeg
for the clips.

```powershell
npm ci
npm run studio
```

There are two compositions with the same video. `Draft` also shows the time and, in red, what the app covers. `Short` is the one to
publish. A take that is not recorded yet shows what to record, so the cut can be watched before the recordings are there.

## Put the recordings in

1. Name each recording after its take and put it in `raw/`, for example `raw/flyby.mkv`.
2. Run `npm run clips`, or `npm run clips -- flyby` for one take. It writes 1920 pixels high H.264 clips to `public/footage`.
3. In `src/data/scenes.ts`, set where the shot starts (`start`), its `speed`, and what stays in the middle of the window (`focus`).

| Take in the script | Files |
|---|---|
| T1 | `finds-pilot`, `flyby`: the same recording, with a different `start` |
| T2 | `ender-pass` |
| T3 | `copper-loss` |
| T4 | `brass-clear`, `brass-loss` |
| T5 | `dish-clear`, `dish-loss` |
| T6 | `goggles-up` |
| T7 | `antenna-brass`, `antenna-dish`, `antenna-ender` |
| T8 | `way-home` |

## Sound

The sound of the game comes with each clip. `public/sfx/static.wav` is the hiss of the static, made by `npm run sounds`, since the mod
has no sound for it. Put the music in `public/music/track.mp3`. The scenes open and close it with `music` in `src/data/scenes.ts`, and
its drop belongs in the middle of scene 7, at 18.5 s of the video: cut the start of the file so that it lands there.

## Render

`npm run draft` makes a small `out/draft.mp4`, and `npm run render` makes `out/create-rc-short.mp4` in full quality.

Recordings, clips, music and renders are not in Git.
