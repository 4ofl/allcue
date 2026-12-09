import { create } from 'zustand';
import { persist } from 'zustand/middleware';

interface Offsets {
  byTrack: Record<string, number>;
  adjust: (id: string, ms: number) => void;
}

/** Positive values delay the lyrics. The offsets don't change the audio clock. */
export const useLyricsOffset = create<Offsets>()(persist(
  (set) => ({
    byTrack: {},
    adjust: (id, ms) => set(({ byTrack }) => {
      const value = Math.min(10_000, Math.max(-10_000, ms));
      const next = { ...byTrack };
      if (value === 0) delete next[id];
      else next[id] = value;
      return { byTrack: next };
    }),
  }),
  { name: 'allcue:lyric-offsets', partialize: ({ byTrack }) => ({ byTrack }) },
));
