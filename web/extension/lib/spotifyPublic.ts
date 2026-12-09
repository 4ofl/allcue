import type { PublicSpotifyPlaylist, SpotifyPage, SpotifyTrack } from '@bitchord/shared/bridge';

const spotifyId = /^[A-Za-z0-9]{22}$/;
const pageSize = 100;
// Same public playlist query as the Android importer.
const playlistQueryHash = '19ff1327c29e99c208c86d7a9d8f1929cfdf3d3202a0ff4253c821f1901aa94d';
const sessions = new Map<string, { token: string; expires: number }>();

function object(value: unknown): Record<string, unknown> {
  return value && typeof value === 'object' ? value as Record<string, unknown> : {};
}

function string(value: unknown): string {
  return typeof value === 'string' ? value.trim() : '';
}

function artwork(row: Record<string, unknown>): string | null {
  const sources = object(row.coverArt).sources;
  const url = Array.isArray(sources) ? string(object(sources[0]).url) : '';
  return /^https:\/\/(?:i\.scdn\.co|image-cdn(?:-[a-z0-9]+)?\.spotifycdn\.com|mosaic\.scdn\.co|playlist-cover\.scdn\.co)\//.test(url) ? url : null;
}

function track(row: Record<string, unknown>, id: string): SpotifyTrack {
  const artists = Array.isArray(row.artists) ? row.artists.map((artist) => string(object(artist).name)).filter(Boolean) : [];
  const duration = Number(row.durationMs ?? row.duration);
  return {
    id, title: string(row.title) || string(row.name),
    artist: artists.join(', ') || string(row.subtitle),
    durationMs: Number.isFinite(duration) && duration > 0 ? duration : 0,
    album: string(object(row.album).name) || null,
    imageUrl: artwork(row),
  };
}

async function embed(kind: 'track' | 'playlist', id: string) {
  if (typeof id !== 'string' || !spotifyId.test(id)) throw new Error('Invalid Spotify ID.');
  const response = await fetch(`https://open.spotify.com/embed/${kind}/${id}`, {
    credentials: 'omit', redirect: 'error', signal: AbortSignal.timeout(12_000),
  });
  if (!response.ok) throw new Error(`Spotify returned HTTP ${response.status} for this public ${kind}.`);
  const html = await response.text();
  const json = /<script\b[^>]*\bid=["']__NEXT_DATA__["'][^>]*>([\s\S]*?)<\/script>/i.exec(html)?.[1];
  if (!json) throw new Error(`Spotify did not provide public ${kind} metadata.`);
  const props = object(object(JSON.parse(json).props).pageProps);
  const state = object(props.state);
  const entity = object(object(state.data).entity ?? props.entity);
  if (!Object.keys(entity).length) throw new Error(`This Spotify ${kind} is unavailable.`);
  if (kind === 'playlist') {
    const token = string(object(object(state.settings).session).accessToken);
    if (token) {
      if (sessions.size >= 16) sessions.delete(sessions.keys().next().value!);
      sessions.set(id, { token, expires: Date.now() + 60_000 });
    } else {
      sessions.delete(id);
    }
  }
  return entity;
}

export async function publicTrack(id: string): Promise<SpotifyTrack> {
  const result = track(await embed('track', id), id);
  if (!result.title || !result.artist) throw new Error('Spotify did not provide a title and artist.');
  return result;
}

export async function publicPlaylist(id: string): Promise<PublicSpotifyPlaylist> {
  const entity = await embed('playlist', id);
  const rows = entity.trackList ?? entity.tracks;
  if (!Array.isArray(rows)) throw new Error('Spotify did not provide the public playlist tracks.');
  const total = Number(entity.totalTracks ?? entity.trackCount);
  const tracks = rows.map((raw, index) => {
    const row = object(raw);
    const uri = string(row.uri);
    const trackId = /^spotify:track:([A-Za-z0-9]{22})$/.exec(uri)?.[1];
    return track(row, trackId ?? `${id}:${index}`);
  });
  return {
    id, name: string(entity.title) || string(entity.name) || 'Spotify playlist',
    owner: string(entity.subtitle) || null, imageUrl: artwork(entity), tracks,
    partial: Number.isFinite(total) ? total > rows.length : rows.length >= pageSize,
  };
}

export async function publicPlaylistPage(id: string, offset: number): Promise<SpotifyPage<SpotifyTrack>> {
  if (typeof id !== 'string' || !spotifyId.test(id)) throw new Error('Invalid Spotify ID.');
  if (!Number.isSafeInteger(offset) || offset < 0) throw new Error('Invalid Spotify playlist offset.');
  if ((sessions.get(id)?.expires ?? 0) <= Date.now()) await embed('playlist', id);
  const token = sessions.get(id)?.token;
  if (!token) throw new Error('Spotify didn’t grant anonymous access to the rest of this playlist.');

  const url = new URL('https://api-partner.spotify.com/pathfinder/v1/query');
  url.search = new URLSearchParams({
    operationName: 'fetchPlaylist',
    variables: JSON.stringify({ uri: `spotify:playlist:${id}`, offset, limit: pageSize, enableWatchFeedEntrypoint: false }),
    extensions: JSON.stringify({ persistedQuery: { version: 1, sha256Hash: playlistQueryHash } }),
  }).toString();
  const response = await fetch(url, {
    headers: { Authorization: `Bearer ${token}`, 'App-platform': 'WebPlayer', Accept: 'application/json' },
    credentials: 'omit', redirect: 'error', signal: AbortSignal.timeout(12_000),
  });
  if (response.status === 401) sessions.delete(id);
  if (!response.ok) throw new Error(`Spotify returned HTTP ${response.status} at track ${offset + 1}.`);
  const root = object(await response.json());
  const content = object(object(object(root.data).playlistV2).content);
  const { items, totalCount: total } = content;
  if (!Array.isArray(items) || typeof total !== 'number' || !Number.isSafeInteger(total) || total < 0 ||
    items.length > pageSize || (!items.length && offset < total)) {
    throw new Error(`Spotify didn’t return a complete page at track ${offset + 1}.`);
  }
  return {
    total, raw: items.length,
    items: items.map((item, index) => {
      const row = object(object(object(item).itemV2).data);
      const uri = /^spotify:track:([A-Za-z0-9]{22})$/.exec(string(row.uri))?.[1];
      const artists = object(row.artists).items;
      return track({
        ...row,
        artists: Array.isArray(artists) ? artists.map((artist) => object(object(artist).profile)) : [],
        durationMs: object(row.trackDuration).totalMilliseconds,
        album: row.albumOfTrack,
      }, uri ?? `${id}:${offset + index}`);
    }),
  };
}
