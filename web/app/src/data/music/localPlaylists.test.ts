// @vitest-environment happy-dom
import { expect, test, vi } from 'vitest';
import { createLocalPlaylist, importLocalPlaylist, parseSpotifyExport, type LocalPlaylist } from './localPlaylists';
import { fetchPublicSpotifyPlaylistPage } from '@/data/spotify/api';

const storage = vi.hoisted(() => new Map<string, LocalPlaylist>());
vi.mock('idb', () => ({
  openDB: async () => {
    const store = {
      get: async (id: string) => structuredClone(storage.get(id)),
      put: async (playlist: LocalPlaylist) => storage.set(playlist.id, structuredClone(playlist)),
    };
    return {
      add: async (_name: string, playlist: LocalPlaylist) => store.put(playlist),
      get: async (_name: string, id: string) => store.get(id),
      transaction: () => ({ store, done: Promise.resolve() }),
    };
  },
}));
vi.mock('@/data/spotify/api', () => ({ fetchPublicSpotifyPlaylistPage: vi.fn(), matchToYouTube: vi.fn(async () => null) }));

test('Spotify exports keep playlist boundaries, track order, repeats, and credited artists', () => {
  const track = (name: string) => ({
    track: { trackName: name, artistName: 'Artist', albumName: 'Album' },
  });
  expect(parseSpotifyExport({ playlists: [
    { name: 'First', items: [track('One'), track('Two'), track('One')] },
    { name: 'Second', items: [track('Three')] },
  ] }).map((playlist) => [playlist.title, playlist.tracks.map((row) => [row.title, row.artist])])).toEqual([
    ['First', [['One', 'Artist'], ['Two', 'Artist'], ['One', 'Artist']]],
    ['Second', [['Three', 'Artist']]],
  ]);
});

test('finishes an existing truncated import and resumes from the last saved Spotify page', async () => {
  const spotifyId = '44OL1ByDIJvjBCLemwKt1D';
  const track = { id: 'same-track', title: 'Track', artist: 'Artist', durationMs: 0, album: null, imageUrl: null };
  const initial = await createLocalPlaylist('Cassettes fixture', Array(100).fill(track), `https://open.spotify.com/playlist/${spotifyId}`, true);
  storage.get(initial.id)!.rows[0]!.status = 'unmatched';
  vi.mocked(fetchPublicSpotifyPlaylistPage)
    .mockResolvedValueOnce({ items: [{ ...track, title: 'Track 101' }], total: 103, raw: 1 })
    .mockRejectedValueOnce(new Error('Spotify returned HTTP 429 at track 102.'))
    .mockResolvedValueOnce({ items: [track, track], total: 103, raw: 2 });
  await importLocalPlaylist(initial.id);
  expect(storage.get(initial.id)).toMatchObject({ partial: true, sourceError: expect.stringContaining('HTTP 429') });
  expect(storage.get(initial.id)!.rows).toHaveLength(101);
  await importLocalPlaylist(initial.id, true);
  expect(vi.mocked(fetchPublicSpotifyPlaylistPage).mock.calls).toEqual([[spotifyId, 100], [spotifyId, 101], [spotifyId, 101]]);
  const finished = storage.get(initial.id)!;
  expect(finished).toMatchObject({ partial: false });
  expect(finished.sourceError).toBeUndefined();
  expect(finished.rows).toHaveLength(103);
  expect(finished.rows[100]?.original?.title).toBe('Track 101');
  expect(finished.rows[0]?.status).toBe('unmatched');
});
