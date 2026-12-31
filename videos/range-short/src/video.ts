export const FPS = 60;
export const WIDTH = 1080;
export const HEIGHT = 1920;

/** What the app covers in a short. Nothing to read goes there. */
export const SAFE = { top: 180, bottom: 360, right: 160 } as const;

export const frames = (seconds: number) => Math.round(seconds * FPS);
