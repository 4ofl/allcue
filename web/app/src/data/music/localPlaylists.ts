import { openDB, type DBSchema } from 'idb';
import { useQuery } from '@tanstack/react-query';
import type { SpotifyTrack } from '@bitchord/shared/bridge';
import { queryClient } from '@/lib/queryClient';
import { fetchPublicSpotifyPlaylistPage, matchToYouTube } from '@/data/spotify/api';
import type { Track } from './types';

interface PlaylistRow {
  original: SpotifyTrack | null;
  track: Track | null;
  status: 'pending' | 'matched' | 'unmatched';
}

export interface LocalPlaylist {
  id: string;
  title: string;
  rows: PlaylistRow[];
  source?: string;
  artwork?: string;
  partial?: boolean;
  sourceError?: string;
  error?: string;
}

interface Schema extends DBSchema { playlists: { key: string; value: LocalPlaylist } }
let database: ReturnType<typeof openDB<Schema>> | undefined;
const db = () => database ??= openDB<Schema>('allcue-library', 1, {
  upgrade(database) { database.createObjectStore('playlists', { keyPath: 'id' }); },
}).catch((error: unknown) => { database = undefined; throw error; });
const key = ['local-playlists'] as const;
const refreshed = () => void queryClient.invalidateQueries({ queryKey: key });

export function useLocalPlaylists() {
  return useQuery({ queryKey: key, queryFn: async () => (await db()).getAll('playlists') });
}

export async function createLocalPlaylist(title: string, tracks: SpotifyTrack[] = [], source?: string, partial?: boolean, artwork?: string | null) {
  const playlist: LocalPlaylist = {
    id: crypto.randomUUID(), title: title.trim(), rows: tracks.map((original) => ({ original, track: null, status: 'pending' })),
    ...(source && { source }), ...(partial && { partial }), ...(artwork && { artwork }),
  };
  if (!playlist.title) throw new Error('Give the playlist a name.');
  await (await db()).add('playlists', playlist);
  refreshed();
  return playlist;
}

export function localPlaylistArtwork(playlist: LocalPlaylist): string | null {
  if (playlist.artwork) return playlist.artwork;
  for (const row of playlist.rows) {
    const artwork = row.original?.imageUrl ?? row.track?.thumbnail;
    if (artwork) return artwork;
  }
  return null;
}

async function edit(id: string, change: (playlist: LocalPlaylist) => void) {
  const transaction = (await db()).transaction('playlists', 'readwrite');
  const playlist = await transaction.store.get(id);
  if (playlist) {
    change(playlist);
    await transaction.store.put(playlist);
  }
  await transaction.done;
  refreshed();
  return Boolean(playlist);
}

export function saveLocalTrack(id: string, track: Track, replace?: number) {
  return edit(id, (playlist) => {
    if (replace === undefined) playlist.rows.push({ original: null, track, status: 'matched' });
    else if (playlist.rows[replace]?.status === 'unmatched') {
      playlist.rows[replace] = { original: playlist.rows[replace].original, track, status: 'matched' };
    }
  });
}

const running = new Map<string, Promise<void>>();

async function loadSpotifyPages(id: string) {
  for (;;) {
    const playlist = await (await db()).get('playlists', id);
    if (!playlist?.partial || playlist.sourceError) return;
    const spotifyId = /^https:\/\/open\.spotify\.com\/playlist\/([A-Za-z0-9]{22})$/.exec(playlist.source ?? '')?.[1];
    if (!spotifyId) return;
    const offset = playlist.rows.filter((row) => row.original !== null).length;
    let page: Awaited<ReturnType<typeof fetchPublicSpotifyPlaylistPage>>;
    try {
      page = await fetchPublicSpotifyPlaylistPage(spotifyId, offset);
    } catch (error) {
      await edit(id, (current) => {
        current.sourceError = error instanceof Error ? error.message : 'Couldn’t load the next Spotify page.';
      });
      return;
    }
    await edit(id, (current) => {
      if (current.rows.filter((row) => row.original !== null).length !== offset) return;
      const index = current.rows.findIndex((row) => row.original === null);
      current.rows.splice(index < 0 ? current.rows.length : index, 0, ...page.items.map((original): PlaylistRow => ({
        original, track: null, status: 'pending',
      })));
      current.partial = offset + page.raw < page.total;
    });
  }
}

async function runImport(id: string, retry: boolean) {
  if (retry) await edit(id, (playlist) => {
    delete playlist.sourceError;
    delete playlist.error;
  });
  await loadSpotifyPages(id);
  for (;;) {
    const playlist = await (await db()).get('playlists', id);
    if (!playlist || playlist.error) return;
    const batch = playlist.rows.flatMap((row, index) =>
      row.status === 'pending' && row.original ? [{ index, original: row.original }] : []).slice(0, 4);
    if (!batch.length) return;
    const results = await Promise.allSettled(batch.map(({ original }) => matchToYouTube(original)));
    const failed = results.some((result) => result.status === 'rejected');
    await edit(id, (current) => {
      for (const [i, result] of results.entries()) {
        const row = current.rows[batch[i]!.index];
        if (row?.status !== 'pending' || result.status !== 'fulfilled') continue;
        row.track = result.value;
        row.status = result.value ? 'matched' : 'unmatched';
      }
      if (failed) current.error = 'The music search couldn’t finish. Retry to continue from the remaining tracks.';
    });
    if (failed) return;
  }
}

export function importLocalPlaylist(id: string, retry = false) {
  const active = running.get(id);
  if (active) return active;
  const task = (navigator.locks
    ? navigator.locks.request(`allcue-playlist:${id}`, () => runImport(id, retry))
    : runImport(id, retry)).finally(() => running.delete(id));
  running.set(id, task);
  return task;
}

export async function resumePlaylistImports() {
  for (const playlist of await (await db()).getAll('playlists')) {
    if ((playlist.partial && !playlist.sourceError) || (!playlist.error && playlist.rows.some((row) => row.status === 'pending'))) {
      void importLocalPlaylist(playlist.id).catch(console.error);
    }
  }
}

/** Spotify's account-data Playlist JSON, with the original order and repeated entries. */
export function parseSpotifyExport(value: unknown): { title: string; tracks: SpotifyTrack[] }[] {
  type Entry = { track?: { trackName?: string; artistName?: string; albumName?: string; trackUri?: string } | null };
  const root = value as { playlists?: { name?: string; items?: Entry[] }[] } | null;
  if (!Array.isArray(root?.playlists)) throw new Error('Choose a Spotify Playlist JSON export.');
  const lists = root.playlists.flatMap((list) => {
    if (typeof list?.name !== 'string' || !list.name.trim() || !Array.isArray(list.items)) return [];
    const tracks = list.items.flatMap((entry, index) => {
      const track = entry?.track;
      if (typeof track?.trackName !== 'string' || typeof track.artistName !== 'string') return [];
      const id = typeof track.trackUri === 'string' ? /^spotify:track:([A-Za-z0-9]{22})$/.exec(track.trackUri)?.[1] : undefined;
      return [{
        id: id ?? `export:${index}`, title: track.trackName, artist: track.artistName,
        album: typeof track.albumName === 'string' ? track.albumName : null, durationMs: 0, imageUrl: null,
      }];
    });
    return [{ title: list.name, tracks }];
  });
  if (!lists.length) throw new Error('This file contains no Spotify playlists.');
  return lists;
}
