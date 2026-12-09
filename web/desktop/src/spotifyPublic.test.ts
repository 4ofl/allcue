import { afterEach, expect, test, vi } from 'vitest';
import { publicPlaylist, publicPlaylistPage, publicTrack } from '../../extension/lib/spotifyPublic';

const id = '44OL1ByDIJvjBCLemwKt1D';

afterEach(() => vi.unstubAllGlobals());

test('reads public embed metadata in order without credentials and flags an incomplete preview', async () => {
  const track = { uri: `spotify:track:${id}`, title: 'First', subtitle: 'Artist', duration: 120_000 };
  const body = { props: { pageProps: { state: { data: { entity: {
    title: 'Playlist', trackList: [track, { title: 'Second', subtitle: 'Another Artist' }, track], trackCount: 4,
    coverArt: { sources: [{ url: 'https://image-cdn-fa.spotifycdn.com/image/fixture' }] },
  } } } } } };
  const fetch = vi.fn(async () => new Response(`<script type="application/json" id="__NEXT_DATA__">${JSON.stringify(body)}</script>`));
  vi.stubGlobal('fetch', fetch);
  const playlist = await publicPlaylist(id);
  expect(playlist.tracks.map((row) => row.title)).toEqual(['First', 'Second', 'First']);
  expect(playlist.tracks[0]).toMatchObject({ artist: 'Artist', durationMs: 120_000 });
  expect(playlist.partial).toBe(true);
  expect(playlist.imageUrl).toBe('https://image-cdn-fa.spotifycdn.com/image/fixture');
  expect(fetch).toHaveBeenCalledWith(`https://open.spotify.com/embed/playlist/${id}`, expect.objectContaining({ credentials: 'omit', redirect: 'error' }));
});

test('rejects invalid IDs before fetch and surfaces upstream access errors', async () => {
  const fetch = vi.fn(async () => new Response(null, { status: 429 }));
  vi.stubGlobal('fetch', fetch);
  await expect(publicTrack('../playlist/anything')).rejects.toThrow('Invalid Spotify ID');
  expect(fetch).not.toHaveBeenCalled();
  await expect(publicTrack(id)).rejects.toThrow('HTTP 429');
});

test('continues past the 100-track embed with ordered Spotify pages and keeps repeats', async () => {
  const playlistId = '11OL1ByDIJvjBCLemwKt1D';
  const offsets: number[] = [];
  const artist = { profile: { name: 'Artist' } };
  const row = { itemV2: { data: { uri: `spotify:track:${id}`, name: 'Repeated track', artists: { items: [artist] } } } };
  vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, options: RequestInit) => {
    const url = new URL(String(input));
    if (url.hostname === 'open.spotify.com') {
      const body = { props: { pageProps: { state: {
        settings: { session: { accessToken: 'fixture' } },
        data: { entity: { title: 'Long playlist', trackList: Array.from({ length: 100 }, (_, i) => ({ title: `Track ${i + 1}` })) } },
      } } } };
      return new Response(`<script id="__NEXT_DATA__">${JSON.stringify(body)}</script>`);
    }
    expect(url.hostname).toBe('api-partner.spotify.com');
    expect(new Headers(options.headers).get('Authorization')).toBe('Bearer fixture');
    const offset: number = JSON.parse(url.searchParams.get('variables')!).offset;
    offsets.push(offset);
    const items = offset === 100 ? Array(100).fill(row) : [row, row];
    return Response.json({ data: { playlistV2: { content: { items, totalCount: 202 } } } });
  }));
  const first = await publicPlaylist(playlistId);
  expect(first).toMatchObject({ partial: true });
  const next = await publicPlaylistPage(playlistId, first.tracks.length);
  const last = await publicPlaylistPage(playlistId, first.tracks.length + next.raw);
  expect(offsets).toEqual([100, 200]);
  expect(first.tracks.length + next.raw + last.raw).toBe(last.total);
  expect(last.items.map((item) => item.title)).toEqual(['Repeated track', 'Repeated track']);
});

test('refuses to treat a failed continuation as the end of the playlist', async () => {
  const playlistId = '22OL1ByDIJvjBCLemwKt1D';
  const body = { props: { pageProps: { state: {
    settings: { session: { accessToken: 'fixture' } },
    data: { entity: { title: 'Long playlist' } },
  } } } };
  vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => String(input).includes('open.spotify.com')
    ? new Response(`<script id="__NEXT_DATA__">${JSON.stringify(body)}</script>`)
    : new Response(null, { status: 429 })));
  await expect(publicPlaylistPage(playlistId, 100)).rejects.toThrow('HTTP 429 at track 101');
});
