import { useEffect } from 'react';
import { useParams } from 'react-router';
import { DetailHeader } from '@/components/music/DetailHeader';
import { playList, shuffleList } from '@/components/music/play';
import { LoadError, LoadMoreError, NeedsExtension } from '@/components/music/States';
import { TrackList } from '@/components/music/TrackList';
import { continuePlaylist } from '@/data/music/playlistContinuation';
import { usePlaylist, useYouTubeReady } from '@/data/music/queries';
import { useArtworkColor } from '@/lib/artworkColor';
import { usePageTint } from '@/lib/usePageTint';
import { PlaylistSkeleton } from '@/skeletons/PageSkeletons';
import { detailFooter } from './pageStyles';

/** A playlist (report §14): header, then the artwork track list, loading on as you scroll. */
export default function PlaylistPage() {
  const id = decodeURIComponent(useParams().id ?? '');
  const { missing } = useYouTubeReady();
  const playlist = usePlaylist(id);
  const header = playlist.data?.pages[0]?.header ?? null;
  usePageTint(useArtworkColor(header?.thumbnail));

  const { hasNextPage, isFetching, isFetchNextPageError, fetchNextPage } = playlist;
  useEffect(() => {
    if (hasNextPage && !isFetching && !isFetchNextPageError) void fetchNextPage({ cancelRefetch: false });
  }, [hasNextPage, isFetching, isFetchNextPageError, fetchNextPage]);

  if (missing) return <NeedsExtension />;
  if (playlist.isError && !playlist.data) return <LoadError error={playlist.error} onRetry={() => void playlist.refetch()} />;
  if (!playlist.data || !header) return <PlaylistSkeleton />;

  const tracks = playlist.data.pages.flatMap((page) => page.tracks);
  const playable = tracks.filter((track) => !track.unavailable);
  const context = { source: { title: header.title, type: 'playlist' as const, id } };
  const play = (at: number) => {
    if (!playable.length || at < 0) return;
    const source = { ...context.source };
    playList(playable, at, { source }, hasNextPage);
    if (hasNextPage) continuePlaylist(id, source, playlist.data!.pages.length);
  };
  return (
    <>
      <DetailHeader
        info={header}
        source={context.source}
        canPlay={playable.length > 0}
        canShuffle={playable.length > 0 && !hasNextPage}
        onPlay={() => play(0)}
        onShuffle={() => shuffleList(playable, context)}
      />
      {hasNextPage && !isFetchNextPageError && <div role="status" className="mx-(--body-gutter) pb-3 type-callout text-secondary">{tracks.length} tracks loaded · Loading more…</div>}
      {isFetchNextPageError && <LoadMoreError onRetry={() => void fetchNextPage({ cancelRefetch: false })} />}
      <TrackList tracks={tracks} variant="playlist" source={context.source} onPlayRow={(i) => play(playable.indexOf(tracks[i]!))} />
      <footer className={detailFooter}>
        <p>{header.meta || (hasNextPage ? '' : `${tracks.length} tracks`)}</p>
      </footer>
    </>
  );
}
