import { useMutation, useQuery } from '@tanstack/react-query';
import { FolderOpen, Music2, Play, Plus } from 'lucide-react';
import { Navigate, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { EmptyState } from '@/components/music/States';
import { TrackMenu } from '@/components/music/TrackMenu';
import { audioTrack, useRecents } from '@/data/music/localLibrary';
import { desktop } from '@/desktop';
import { usePlayer } from '@/state/player';

const sections = {
  recents: { title: 'Recents', empty: 'Songs you play will appear here.' },
  downloads: { title: 'Downloads', empty: 'Songs you download will appear here for offline playback.' },
  files: { title: 'Local Files', empty: 'Add audio files from your computer. AllCue plays them from their original location.' },
} as const;

const action = 'inline-flex h-9 items-center gap-2 rounded-pill border border-current/15 bg-quinary px-4 text-sm text-primary hover:brightness-110 disabled:opacity-50';

export default function LocalLibraryPage() {
  const { section } = useParams();
  const current = section === 'downloads' || section === 'files' ? section : 'recents';
  const recents = useRecents((s) => s.tracks);
  const playing = usePlayer((s) => s.nowPlaying?.videoId);
  const library = desktop?.library;
  const files = useQuery({
    queryKey: ['desktop', 'library', current],
    queryFn: () => library!.list(current === 'downloads' ? 'downloads' : 'files'),
    enabled: !!library && current !== 'recents',
    refetchOnMount: 'always',
  });
  const pick = useMutation({
    mutationFn: () => library!.pick(),
    onSuccess: () => files.refetch(),
  });
  if (section !== current) return <Navigate to="/collection/recents" replace />;

  const { title, empty } = sections[current];
  const tracks = current === 'recents' ? recents : (files.data ?? []).map(audioTrack);
  const source = { type: 'library' as const, title, id: current };

  return (
    <>
      <PageHeader title={title} />
      {library && current !== 'recents' && (
        <div className="mx-(--body-gutter) mt-4 flex flex-wrap gap-2">
          {current === 'files' ? (
            <button className={action} disabled={pick.isPending} onClick={() => pick.mutate()}>
              <Plus size={16} /> Add files
            </button>
          ) : (
            <>
              <button className={action} onClick={() => void desktop?.downloads?.reveal(null)}>
                <FolderOpen size={16} /> Open folder
              </button>
              <button className={action} disabled={files.isFetching} onClick={() => void files.refetch()}>Refresh</button>
            </>
          )}
          {pick.isError && <span role="alert" className="self-center text-sm text-secondary">Couldn’t add those files.</span>}
        </div>
      )}
      {current !== 'recents' && !library ? <EmptyState title="Available in AllCue for Windows" />
        : current !== 'recents' && files.isPending ? <EmptyState title="Loading…" />
        : files.isError && !tracks.length ? <EmptyState title="Couldn’t open the library" detail="Reopen this page to try again." />
        : !tracks.length ? <EmptyState title={empty} />
        : (
          <ul className="mx-(--body-gutter) mt-4 divide-y divide-current/8">
            {tracks.map((track, index) => (
              <li key={track.videoId} className="flex items-center gap-2 py-1">
                <button
                  className="flex min-w-0 flex-1 items-center gap-3 rounded-lg p-2 text-start text-primary hover:bg-quinary focus-visible:bg-quinary"
                  onClick={() => usePlayer.getState().playTracks(tracks, index, source)}
                  aria-label={`Play ${track.title}`}
                  aria-current={playing === track.videoId ? 'true' : undefined}
                >
                  {track.thumbnail
                    ? <img className="size-10 flex-none rounded-md object-cover" src={track.thumbnail} alt="" loading="lazy" />
                    : <span className="grid size-10 flex-none place-items-center rounded-md bg-quinary text-secondary"><Music2 size={18} /></span>}
                  <span className="min-w-0 flex-1">
                    <span className="block truncate">{track.title}</span>
                    {track.artists.length > 0 && <span className="block truncate text-sm text-secondary">{track.artists.map((artist) => artist.name).join(', ')}</span>}
                  </span>
                  <Play className={playing === track.videoId ? 'text-key' : 'text-secondary'} size={16} />
                </button>
                <button
                  className="grid size-9 flex-none place-items-center rounded-lg text-secondary hover:bg-quinary hover:text-primary"
                  onClick={() => usePlayer.getState().addToQueue([track], source)}
                  aria-label={`Add ${track.title} to queue`}
                ><Plus size={16} /></button>
                <TrackMenu track={track} source={source} className="grid size-9 flex-none place-items-center rounded-lg text-secondary hover:bg-quinary" />
              </li>
            ))}
          </ul>
        )}
    </>
  );
}
