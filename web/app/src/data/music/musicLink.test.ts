import { expect, test, vi } from 'vitest';
import { parseMusicLink, resolveMusicLink } from './musicLink';
import { fetchPublicSpotifyTrack, matchToYouTube } from '@/data/spotify/api';

vi.mock('@/data/spotify/api', () => ({ fetchPublicSpotifyTrack: vi.fn(), fetchPublicSpotifyPlaylist: vi.fn(), matchToYouTube: vi.fn() }));

test('watch links with a playlist resolve to the video, and explicit playlist links keep the playlist', () => {
  expect(parseMusicLink('https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc')).toMatchObject({ kind: 'youtube-track', id: 'dQw4w9WgXcQ' });
  expect(parseMusicLink('https://youtu.be/dQw4w9WgXcQ')).toMatchObject({ kind: 'youtube-track', id: 'dQw4w9WgXcQ' });
  expect(parseMusicLink('https://music.youtube.com/playlist?list=PLabc')).toMatchObject({ kind: 'youtube-playlist', id: 'PLabc' });
  expect(parseMusicLink('https://youtube.com.example/watch?v=dQw4w9WgXcQ')).toBeNull();
  expect(parseMusicLink('Cmon Fred again')).toBeNull();
});

test('Spotify track without an exact match has no playable result', async () => {
  const id = '44OL1ByDIJvjBCLemwKt1D';
  const link = parseMusicLink(`spotify:track:${id}`)!;
  const recording = { id, title: 'Cmon (LATIN MAFIA & Fred edit)', artist: 'Fred again.., Brian Eno, LATIN MAFIA', durationMs: 0, album: null, imageUrl: null };
  vi.mocked(fetchPublicSpotifyTrack).mockResolvedValue(recording);
  vi.mocked(matchToYouTube).mockResolvedValue(null);
  await expect(resolveMusicLink(link)).resolves.toBeNull();
  expect(matchToYouTube).toHaveBeenCalledWith(recording);
});
