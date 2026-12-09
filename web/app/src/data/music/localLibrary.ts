import type { Track } from '@/data/music/types';
import { create } from 'zustand';
import { persist } from 'zustand/middleware';

export interface DesktopAudio {
  id: string;
  title: string;
}

export function isLocalAudio(id: string): boolean {
  return id.startsWith('local:');
}

export function audioTrack(file: DesktopAudio): Track {
  return {
    videoId: `local:${file.id}`, title: file.title, artists: [], album: null,
    durationSec: null, explicit: false, thumbnail: null, index: null, plays: null,
  };
}

interface Recents {
  tracks: Track[];
  record: (track: Track) => void;
}

export const useRecents = create<Recents>()(persist(
  (set) => ({
    tracks: [],
    record: (track) => set((state) => {
      if (state.tracks[0]?.videoId === track.videoId) return state;
      return { tracks: [track, ...state.tracks.filter((entry) => entry.videoId !== track.videoId)].slice(0, 100) };
    }),
  }),
  { name: 'allcue:recents', partialize: (state) => ({ tracks: state.tracks }) },
));
