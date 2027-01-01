import { getStaticFiles } from '@remotion/studio';

/** Whether a file of public/ is there. Recordings and the track are not in Git. */
export const has = (name: string) => getStaticFiles().some((file) => file.name === name);
