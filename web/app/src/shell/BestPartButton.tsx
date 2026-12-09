import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { bestPartStart, fetchReplayPeak } from '@/lyrics/bestPart';
import { useLyrics } from '@/lyrics/useLyrics';
import { getPlayhead, usePlayer } from '@/state/player';
import { clock } from './useScrubber';

export function BestPartButton() {
  const id = usePlayer((s) => s.nowPlaying?.videoId ?? '');
  const duration = usePlayer((s) => s.nowPlaying?.durationSec ?? 0);
  const lyrics = useLyrics();
  const peak = useQuery({
    queryKey: ['replay-peak', id, duration],
    enabled: /^[A-Za-z0-9_-]{11}$/.test(id) && duration >= 60,
    queryFn: () => fetchReplayPeak(id, Math.round(duration * 1000)),
    staleTime: 30 * 60_000, retry: false,
  });
  const start = bestPartStart(peak.data ?? null, lyrics.data?.synced ? lyrics.data.lines : [], duration * 1000);
  const [before, setBefore] = useState(false);
  useEffect(() => {
    const update = () => setBefore(start !== null && (getPlayhead()?.sec ?? 0) + 0.25 < start / 1000);
    update();
    if (start === null) return;
    const timer = setInterval(update, 250);
    return () => clearInterval(timer);
  }, [id, start]);
  if (start === null || !before) return null;
  return (
    <button type="button" className="self-start rounded-pill bg-quinary px-2.5 py-1 text-xs text-primary hover:bg-quaternary"
      onClick={() => usePlayer.getState().seek(start / 1000)}>
      Best Part · {clock(start / 1000)}
    </button>
  );
}
