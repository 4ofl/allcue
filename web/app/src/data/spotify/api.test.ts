import { expect, test, vi } from 'vitest';
import { searchSongs } from '@/data/music/api';
import type { Track } from '@/data/music/types';
import { matchToYouTube } from './api';

vi.mock('@/data/music/api', () => ({ searchSongs: vi.fn() }));

test('does not substitute the original Cmon for the LATIN MAFIA edit', async () => {
  const original: Track = {
    videoId: 'original', title: 'Cmon', artists: [{ name: 'Fred again..', id: null }, { name: 'Brian Eno', id: null }],
    album: null, durationSec: 189, explicit: false, thumbnail: null, index: null, plays: null,
  };
  vi.mocked(searchSongs).mockResolvedValue([original]);
  await expect(matchToYouTube({
    id: 'edit', title: 'Cmon (LATIN MAFIA & Fred edit)', artist: 'Fred again.., Brian Eno, LATIN MAFIA',
    durationMs: 189_000, album: null, imageUrl: null,
  })).resolves.toBeNull();
  await expect(matchToYouTube({
    id: 'original', title: 'Cmon', artist: 'Fred again.., Brian Eno',
    durationMs: 189_000, album: null, imageUrl: null,
  })).resolves.toEqual(original);
});
