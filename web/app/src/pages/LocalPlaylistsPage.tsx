import { useMutation, useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { useParams, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { SquareLockup } from '@/components/music/Lockups';
import { DetailHeader } from '@/components/music/DetailHeader';
import { EmptyState, LoadError } from '@/components/music/States';
import { TrackList } from '@/components/music/TrackList';
import { playList, shuffleList } from '@/components/music/play';
import { searchSongs } from '@/data/music/api';
import { createLocalPlaylist, importLocalPlaylist, localPlaylistArtwork, parseSpotifyExport, saveLocalTrack, useLocalPlaylists, type LocalPlaylist } from '@/data/music/localPlaylists';
import { parseMusicLink } from '@/data/music/musicLink';
import { useYouTubeReady } from '@/data/music/queries';
import { fetchPublicSpotifyPlaylist } from '@/data/spotify/api';
import { settingsUi } from './settingsStyles';
import { seeAllGrid } from './pageStyles';

const section = 'mx-(--body-gutter) my-5 flex flex-col gap-3';
const button = 'rounded-pill bg-quaternary px-4 py-2 text-sm text-primary enabled:hover:bg-quinary disabled:opacity-45';

function Collection() {
  const [params] = useSearchParams();
  const [name, setName] = useState('');
  const [url, setUrl] = useState(() => params.get('spotify') ? `https://open.spotify.com/playlist/${params.get('spotify')}` : '');
  const library = useLocalPlaylists();
  const { ready } = useYouTubeReady();
  const create = useMutation({
    mutationFn: () => createLocalPlaylist(name),
    onSuccess: () => setName(''),
  });
  const publicImport = useMutation({
    mutationFn: async () => {
      const link = parseMusicLink(url);
      if (link?.kind !== 'spotify-playlist') throw new Error('Paste a public Spotify playlist link.');
      const data = await fetchPublicSpotifyPlaylist(link.id);
      const playlist = await createLocalPlaylist(data.name, data.tracks, link.url, data.partial, data.imageUrl);
      void importLocalPlaylist(playlist.id).catch(console.error);
      return playlist;
    },
    onSuccess: () => setUrl(''),
  });
  const exportImport = useMutation({
    mutationFn: async (file: File) => {
      if (file.size > 20_000_000) throw new Error('Choose a Spotify playlist file under 20 MB.');
      const lists = parseSpotifyExport(JSON.parse(await file.text()));
      for (const list of lists) {
        const playlist = await createLocalPlaylist(list.title, list.tracks);
        void importLocalPlaylist(playlist.id).catch(console.error);
      }
    },
  });
  return (
    <>
      <PageHeader title="Local Playlists" />
      <section className={section}>
        <form className="flex flex-wrap gap-2" onSubmit={(event) => { event.preventDefault(); create.mutate(); }}>
          <input className={settingsUi.input} aria-label="Playlist name" placeholder="Playlist name" maxLength={120} value={name} onChange={(event) => setName(event.currentTarget.value)} />
          <button className={button} disabled={!name.trim() || create.isPending}>New playlist</button>
        </form>
        <form className="flex flex-wrap gap-2" onSubmit={(event) => { event.preventDefault(); publicImport.mutate(); }}>
          <input className={settingsUi.input} aria-label="Spotify playlist link" placeholder="Spotify playlist link" value={url} onChange={(event) => setUrl(event.currentTarget.value)} />
          <button className={button} disabled={!ready || !url.trim() || publicImport.isPending}>{publicImport.isPending ? 'Reading Spotify…' : 'Import Spotify'}</button>
        </form>
        <label className="text-sm text-secondary">
          Import Spotify playlist JSON
          <input type="file" accept=".json,application/json" className="ms-3" disabled={!ready || exportImport.isPending} onChange={(event) => {
            const file = event.currentTarget.files?.[0];
            event.currentTarget.value = '';
            if (file) exportImport.mutate(file);
          }} />
        </label>
        {!ready && <p className="text-sm text-secondary">Music search must be available to import tracks.</p>}
        {(create.error || publicImport.error || exportImport.error) && <p role="alert" className="text-sm text-secondary">{(create.error ?? publicImport.error ?? exportImport.error)?.message}</p>}
        {library.isError && <LoadError error={library.error} onRetry={() => void library.refetch()} />}
      </section>
      {library.data?.length === 0 && <EmptyState title="No local playlists yet" />}
        <ul className={seeAllGrid}>
          {[...(library.data ?? [])].sort((a, b) => a.title.localeCompare(b.title)).map((playlist) => {
            const pending = playlist.rows.filter((row) => row.status === 'pending').length;
            return (
              <li key={playlist.id}>
                <SquareLockup to={`/collection/playlists/${playlist.id}`} item={{
                  kind: 'playlist', id: `local:${playlist.id}`, title: playlist.title,
                  subtitle: playlist.error || playlist.sourceError ? 'Import paused' : playlist.partial ? 'Loading from Spotify…' : pending ? `${pending} to match` : `${playlist.rows.length} tracks`,
                  thumbnail: localPlaylistArtwork(playlist), artists: [], album: null,
                  durationSec: null, wide: false, explicit: false,
                }} />
              </li>
            );
          })}
        </ul>
    </>
  );
}

function ReviewTrack({ playlist, index }: { playlist: LocalPlaylist; index: number }) {
  const original = playlist.rows[index]?.original;
  const [query, setQuery] = useState([original?.title, original?.artist].filter(Boolean).join(' '));
  const search = useMutation({ mutationFn: () => searchSongs(query.trim()) });
  const save = useMutation({ mutationFn: (track: NonNullable<LocalPlaylist['rows'][number]['track']>) => saveLocalTrack(playlist.id, track, index) });
  return (
    <div className="flex flex-col gap-2 border-t border-current/10 py-3">
      <p>{original?.title || 'Unknown track'}{original?.artist ? ` · ${original.artist}` : ''}</p>
      <form className="flex gap-2" onSubmit={(event) => { event.preventDefault(); search.mutate(); }}>
        <input className={settingsUi.input} aria-label="Find a replacement" value={query} onChange={(event) => setQuery(event.currentTarget.value)} />
        <button className={button} disabled={!query.trim() || search.isPending}>{search.isPending ? 'Searching…' : 'Find match'}</button>
      </form>
      {search.isError && <p role="alert">Couldn’t search. Try again.</p>}
      {search.data?.length === 0 && <p>No results.</p>}
      {search.data?.slice(0, 8).map((track) => (
        <button key={track.videoId} className="self-start rounded-lg p-2 text-start hover:bg-quinary" disabled={save.isPending} onClick={() => save.mutate(track)}>
          Use {track.title} · {track.artists.map((artist) => artist.name).join(', ')}
        </button>
      ))}
      {save.isError && <p role="alert">Couldn’t save the replacement.</p>}
    </div>
  );
}

function Playlist({ playlist }: { playlist: LocalPlaylist }) {
  const [review, setReview] = useState<number | null>(null);
  const retry = useMutation({ mutationFn: () => importLocalPlaylist(playlist.id, true) });
  const tracks = playlist.rows.flatMap((row) => row.track ? [row.track] : []);
  const pending = playlist.rows.filter((row) => row.status === 'pending').length;
  const misses = playlist.rows.flatMap((row, i) => row.status === 'unmatched' ? [i] : []);
  const source = { type: 'playlist' as const, title: playlist.title, id: `local:${playlist.id}` };
  return (
    <>
      <DetailHeader
        info={{ title: playlist.title, subtitle: 'Local playlist', meta: `${tracks.length} playable · ${playlist.rows.length} tracks`, description: null,
          thumbnail: localPlaylistArtwork(playlist), artists: [], explicit: false, library: null }}
        source={source} canPlay={tracks.length > 0} canShuffle={tracks.length > 0 && !pending && !playlist.partial}
        onPlay={() => playList(tracks, 0, { source })} onShuffle={() => shuffleList(tracks, { source })}
      />
      {playlist.sourceError || playlist.error ? (
        <div className={section}>
          {playlist.sourceError && <p role="alert">{playlist.sourceError} Saved tracks are still available. You can also import the full Spotify JSON export.</p>}
          {playlist.error && <p role="alert">{playlist.error}</p>}
          <button className={`${button} self-start`} disabled={retry.isPending} onClick={() => retry.mutate()}>Resume import</button>
          {retry.isError && <p role="alert">Couldn’t resume the import.</p>}
        </div>
      ) : playlist.partial ? <p role="status" className={section}>Loading from Spotify · {playlist.rows.length} tracks saved</p>
        : pending > 0 && <p role="status" className={section}>Matching tracks · {pending} remaining</p>}
      {tracks.length > 0 && <TrackList tracks={tracks} variant="playlist" source={source} />}
      {!playlist.rows.length && <EmptyState title="No tracks yet" detail="Open a track’s menu and choose Add to local playlist." />}
      {misses.length > 0 && (
        <section className={section}>
          <h2 className="type-title-2-emphasized">Needs review · {misses.length}</h2>
          {misses.map((i) => review === i ? <ReviewTrack key={i} playlist={playlist} index={i} /> : (
            <button key={i} className="self-start rounded-lg p-2 text-start hover:bg-quinary" onClick={() => setReview(i)}>
              {playlist.rows[i]?.original?.title || 'Unknown track'} · {playlist.rows[i]?.original?.artist || 'Unknown artist'}
            </button>
          ))}
        </section>
      )}
    </>
  );
}

function PlaylistById({ id }: { id: string }) {
  const library = useLocalPlaylists();
  if (library.isPending) return <EmptyState title="Loading…" />;
  if (library.isError) return <LoadError error={library.error} onRetry={() => void library.refetch()} />;
  const playlist = library.data.find((entry) => entry.id === id);
  return playlist ? <Playlist key={id} playlist={playlist} /> : <EmptyState title="Playlist unavailable" />;
}

export default function LocalPlaylistsPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  return id ? <PlaylistById id={id} /> : <Collection key={params.get('spotify')} />;
}
