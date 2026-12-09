// @vitest-environment happy-dom
import { afterEach, expect, test, vi } from 'vitest';
import type { PlaylistPage, Track } from './types';
import type { QueueSource } from '@/playback/queue/timeline';
import { queryClient } from '@/lib/queryClient';
import { playlistQuery } from './queries';
import { continuePlaylist } from './playlistContinuation';
import { fetchPlaylist } from './api';
import { usePlayer } from '@/state/player';

vi.mock('./api', async (original) => ({ ...await original<typeof import('./api')>(), fetchPlaylist: vi.fn() }));

const source: QueueSource = { type: 'playlist', id: 'PL-test', title: 'Playlist' };
const track = (videoId: string): Track => ({
  videoId, title: videoId, artists: [], album: null, durationSec: null,
  explicit: false, thumbnail: null, index: null, plays: null,
});
const header: PlaylistPage = {
  id: source.id!, title: source.title, tracks: [track('first')], subtitle: '', meta: '',
  description: null, thumbnail: null, artists: [], explicit: false, library: null,
};

afterEach(() => {
  usePlayer.setState({ playlistContinuation: null, playlistPageFailed: false, queue: [], index: -1 });
  queryClient.clear();
  vi.resetAllMocks();
});

test('adds ordered continuations, preserves repeats and leaves the current track in place', async () => {
  vi.mocked(fetchPlaylist).mockResolvedValue({
    page: header, more: async () => ({
      data: [track('second')], next: async () => ({ data: [track('first'), track('fourth')], next: null }),
    }),
  });
  await queryClient.fetchInfiniteQuery(playlistQuery(source.id!));
  const first = { entryId: 'active', source, tier: 'context' as const, track: header.tracks[0]! };
  const radio = { entryId: 'radio', source: null, tier: 'autoplay' as const, track: track('radio') };
  usePlayer.setState({ playlistContinuation: source, queue: [first, radio], index: 0 });
  continuePlaylist(source.id!, source, 1);
  await vi.waitFor(() => expect(usePlayer.getState().playlistContinuation).toBeNull());
  const player = usePlayer.getState();
  expect(player.queue.map((entry) => entry.track.videoId)).toEqual(['first', 'second', 'first', 'fourth', 'radio']);
  expect(player.queue[player.index]).toBe(first);
});

test('a late page does not append after another playlist starts', async () => {
  let finish!: (value: { data: Track[]; next: null }) => void;
  const request = new Promise<{ data: Track[]; next: null }>((resolve) => { finish = resolve; });
  const load = vi.fn(() => request);
  vi.mocked(fetchPlaylist).mockResolvedValue({ page: header, more: load });
  await queryClient.fetchInfiniteQuery(playlistQuery(source.id!));
  usePlayer.setState({ playlistContinuation: source, queue: [], index: -1 });
  continuePlaylist(source.id!, source, 1);
  await vi.waitFor(() => expect(load).toHaveBeenCalledTimes(1));
  const next = { entryId: 'new', source: { ...source, id: 'other' }, tier: 'context' as const, track: track('new') };
  usePlayer.setState({ playlistContinuation: null, queue: [next], index: 0 });
  finish({ data: [track('old')], next: null });
  await vi.waitFor(() => expect(queryClient.isFetching()).toBe(0));
  expect(usePlayer.getState().queue).toEqual([next]);
});

test('retries from the failed page without adding the first page again', async () => {
  const more = vi.fn<NonNullable<Awaited<ReturnType<typeof fetchPlaylist>>['more']>>()
    .mockRejectedValueOnce(new Error('timeout'))
    .mockResolvedValueOnce({ data: [track('second')], next: null });
  vi.mocked(fetchPlaylist).mockResolvedValue({ page: header, more });
  await queryClient.fetchInfiniteQuery(playlistQuery(source.id!));
  queryClient.setQueryDefaults(['music', 'playlist', source.id!], { retry: false });
  const first = { entryId: 'active', source, tier: 'context' as const, track: header.tracks[0]! };
  usePlayer.setState({ playlistContinuation: source, queue: [first], index: 0 });
  continuePlaylist(source.id!, source, 1);
  await vi.waitFor(() => expect(usePlayer.getState().playlistPageFailed).toBe(true));
  const { InfiniteQueryObserver } = await import('@tanstack/react-query');
  const retry = new InfiniteQueryObserver(queryClient, { ...playlistQuery(source.id!), enabled: false });
  await retry.fetchNextPage({ cancelRefetch: false });
  await vi.waitFor(() => expect(usePlayer.getState().playlistContinuation).toBeNull());
  expect(fetchPlaylist).toHaveBeenCalledTimes(1);
  expect(more).toHaveBeenCalledTimes(2);
  expect(usePlayer.getState().queue.map((entry) => entry.track.videoId)).toEqual(['first', 'second']);
});
