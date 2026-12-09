import { InfiniteQueryObserver } from '@tanstack/react-query';
import { queryClient } from '@/lib/queryClient';
import type { QueueSource } from '@/playback/queue/timeline';
import { usePlayer } from '@/state/player';
import { playlistQuery } from './queries';

/** Keep the active playlist loading even when the user leaves its page. */
export function continuePlaylist(id: string, source: QueueSource, loadedPages: number) {
  const observer = new InfiniteQueryObserver(queryClient, { ...playlistQuery(id), enabled: false });
  let seen = loadedPages;
  let stopped = false;
  const stop = () => {
    if (stopped) return;
    stopped = true;
    unsubscribePlayer();
    unsubscribeQuery();
    if (usePlayer.getState().playlistContinuation === source) usePlayer.setState({ playlistContinuation: null });
  };
  const unsubscribePlayer = usePlayer.subscribe((state) => {
    if (state.playlistContinuation !== source) stop();
  });
  const update = () => {
    if (stopped) return;
    const result = observer.getCurrentResult();
    const failed = result.isFetchNextPageError;
    if (failed !== usePlayer.getState().playlistPageFailed) usePlayer.setState({ playlistPageFailed: failed });
    const pages = result.data?.pages ?? [];
    if (pages.length > seen) {
      const extra = pages.slice(seen).flatMap((page) => page.tracks.filter((track) => !track.unavailable));
      seen = pages.length;
      usePlayer.getState().appendPlaylistTracks(extra, source);
    }
    if (!result.hasNextPage && !result.isFetching) stop();
    else if (result.hasNextPage && !result.isFetching && !failed) {
      void observer.fetchNextPage({ cancelRefetch: false }).then(update);
    }
  };
  const unsubscribeQuery = observer.subscribe(() => queueMicrotask(update));
  queueMicrotask(update);
}
