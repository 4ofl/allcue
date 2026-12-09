import { fetchPublicSpotifyPlaylist, fetchPublicSpotifyTrack, matchToYouTube } from '@/data/spotify/api';
import { getInnertube } from '@/playback/youtube/innertube';
import { fetchPlaylist } from './api';
import type { MusicItem } from './types';

type LinkKind = 'youtube-track' | 'youtube-playlist' | 'spotify-track' | 'spotify-playlist';
export interface MusicLink { kind: LinkKind; id: string; url: string }

const youtubeHosts = new Set(['youtube.com', 'www.youtube.com', 'm.youtube.com', 'music.youtube.com', 'youtu.be']);
const videoId = /^[A-Za-z0-9_-]{11}$/;
const playlistId = /^[A-Za-z0-9_-]{2,100}$/;
const spotifyId = /^[A-Za-z0-9]{22}$/;

export function parseMusicLink(input: string): MusicLink | null {
  const value = input.trim();
  const uri = /^spotify:(track|playlist):([A-Za-z0-9]{22})$/.exec(value);
  if (uri) return parseMusicLink(`https://open.spotify.com/${uri[1]}/${uri[2]}`);
  let url: URL;
  try {
    url = new URL(/^(?:(?:www\.|m\.|music\.)?youtube\.com|youtu\.be|open\.spotify\.com)\//i.test(value) ? `https://${value}` : value);
  } catch { return null; }
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password || url.port) return null;
  const parts = url.pathname.split('/').filter(Boolean);
  if (url.hostname === 'open.spotify.com') {
    const path = parts[0]?.startsWith('intl-') || parts[0] === 'embed' ? parts.slice(1) : parts;
    const [kind, id] = path;
    return (kind === 'track' || kind === 'playlist') && id && spotifyId.test(id)
      ? { kind: `spotify-${kind}`, id, url: `https://open.spotify.com/${kind}/${id}` }
      : null;
  }
  if (!youtubeHosts.has(url.hostname)) return null;
  const id = url.hostname === 'youtu.be' ? parts[0] : parts[0] === 'watch'
    ? url.searchParams.get('v') : ['shorts', 'live', 'embed'].includes(parts[0] ?? '') ? parts[1] : null;
  if (id && videoId.test(id)) return { kind: 'youtube-track', id, url: url.href };
  const list = url.searchParams.get('list');
  return parts[0] === 'playlist' && list && playlistId.test(list)
    ? { kind: 'youtube-playlist', id: list.replace(/^VL/, ''), url: url.href }
    : null;
}

export async function resolveMusicLink(link: MusicLink): Promise<{ item: MusicItem; to?: string } | null> {
  const { kind, id } = link;
  const base = { artists: [], album: null, durationSec: null, explicit: false, wide: false };
  if (kind === 'youtube-playlist') {
    const { page } = await fetchPlaylist(id);
    return { item: { ...base, kind: 'playlist', id, title: page.title, subtitle: page.meta || page.subtitle, thumbnail: page.thumbnail } };
  }
  if (kind === 'spotify-playlist') {
    const playlist = await fetchPublicSpotifyPlaylist(id);
    return {
      item: { ...base, kind: 'spotify-playlist', id, title: playlist.name, subtitle: playlist.owner ?? 'Spotify', thumbnail: playlist.imageUrl },
      to: `/collection/playlists?spotify=${id}`,
    };
  }
  if (kind === 'spotify-track') {
    const track = await matchToYouTube(await fetchPublicSpotifyTrack(id));
    return track ? {
      item: { ...track, kind: 'song', id: track.videoId, wide: false, subtitle: track.artists.map((artist) => artist.name).join(', ') },
    } : null;
  }
  const yt = await getInnertube();
  const { basic_info: info, playability_status: playability } = await yt.getBasicInfo(id);
  if (!info.title || (playability && playability.status !== 'OK')) return null;
  return {
    item: {
      ...base, kind: 'video', id, title: info.title, subtitle: info.author ?? '', wide: true,
      artists: info.author ? [{ name: info.author, id: null }] : [],
      thumbnail: info.thumbnail?.at(-1)?.url ?? null, durationSec: info.duration ?? null,
    },
  };
}
