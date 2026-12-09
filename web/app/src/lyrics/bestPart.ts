import { getInnertube } from '@/playback/youtube/innertube';

interface Marker { start: number; duration: number; intensity: number }
interface TimedLine { timeMs: number; text: string; isGap?: boolean }

const head = 5000;
const tail = 30_000;
const minimum = 60_000;

function heatmap(value: unknown): Marker[] {
  if (!value || typeof value !== 'object') return [];
  const node = value as Record<string, unknown>;
  const entity = node.macroMarkersListEntity as { markersList?: { markerType?: unknown; markers?: unknown } } | undefined;
  const list = entity?.markersList;
  if (list?.markerType === 'MARKER_TYPE_HEATMAP' && Array.isArray(list.markers)) {
    return list.markers.flatMap((marker) => {
      const start = Number(marker?.startMillis);
      const duration = Number(marker?.durationMillis);
      const intensity = Number(marker?.intensityScoreNormalized);
      return Number.isFinite(start) && start >= 0 && Number.isFinite(duration) && duration > 0 && Number.isFinite(intensity)
        ? [{ start, duration, intensity: Math.min(1, Math.max(0, intensity)) }] : [];
    }).sort((a, b) => a.start - b.start);
  }
  for (const child of Object.values(node)) {
    const markers = heatmap(child);
    if (markers.length) return markers;
  }
  return [];
}

const median = (items: number[]) => items.sort((a, b) => a - b)[Math.floor(items.length / 2)] ?? 0;

export function replayPeak(value: unknown, durationMs: number): number | null {
  const markers = heatmap(value);
  if (markers.length < 10) return null;
  const duration = durationMs || (markers.at(-1)!.start + markers.at(-1)!.duration);
  if (duration < minimum) return null;
  const segment = median(markers.map((marker) => marker.duration));
  const width = Math.max(1, Math.round(4500 / segment));
  const trendWidth = Math.max(3, Math.round(45_000 / segment));
  const smooth = markers.map((_, i) => {
    const window = markers.slice(Math.max(0, i - width), i + width + 1);
    return window.reduce((sum, item) => sum + item.intensity, 0) / window.length;
  });
  const trend = smooth.map((_, i) => median(smooth.slice(Math.max(1, i - trendWidth), i + trendWidth + 1)));
  const rise = (i: number, intensity = smooth[i]!) => intensity / Math.max(0.05, trend[i]!) - 1;
  // Keep the opening samples out of the candidate's smoothing window.
  const firstCandidate = Math.max(head, (2 + width) * segment);
  const eligible = (i: number) => markers[i] && markers[i]!.start >= firstCandidate && markers[i]!.start <= duration - tail;
  let peak = -1;
  for (let i = 0; i < markers.length; i++) {
    if (eligible(i) && (peak === -1 || rise(i) > rise(peak))) peak = i;
  }
  if (peak < 0 || rise(peak) < 0.08 || smooth[peak]! - trend[peak]! < 0.03) return null;
  const threshold = rise(peak) / 2;
  let start = peak;
  while (eligible(start - 1) && rise(start - 1) >= threshold) start--;
  for (let i = start; i <= peak; i++) {
    if (rise(i, markers[i]!.intensity) >= threshold) return markers[i]!.start;
  }
  return markers[start]!.start;
}

const lyricKey = (text: string) => text.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');

export function bestPartStart(peak: number | null, lines: TimedLine[], durationMs: number): number | null {
  if (durationMs > 0 && durationMs < minimum) return null;
  const timed = lines.filter((line) => line.timeMs >= 0 && !line.isGap && line.text.trim());
  const end = durationMs > 0 ? durationMs - tail : Infinity;
  let time = peak !== null && peak <= end ? peak : null;
  if (time === null && timed.length >= 4) {
    const keys = timed.map((line) => lyricKey(line.text));
    const counts = new Map<string, number>();
    for (const key of keys) if (key.length >= 4) counts.set(key, (counts.get(key) ?? 0) + 1);
    const most = Math.max(1, ...counts.values());
    const first = timed.findIndex((line, i) => most > 1 && counts.get(keys[i]!) === most && line.timeMs >= head && line.timeMs <= end);
    if (first >= 0) {
      let start = first;
      while (start > Math.max(0, first - 4) && timed[start - 1]!.timeMs >= head &&
        (counts.get(keys[start - 1]!) ?? 0) >= Math.max(2, most - 1)) start--;
      time = timed[start]!.timeMs;
    }
  }
  if (time === null) return null;
  const target = time;
  const distance = (ms: number) => Math.abs(ms - target) + (ms > target ? 1500 : 0);
  const nearest = timed.map((line) => line.timeMs).filter((ms) => ms >= target - 4000 && ms <= target + 1500)
    .sort((a, b) => distance(a) - distance(b))[0];
  return Math.max(0, nearest === undefined ? target - 1000 : nearest - 250);
}

export async function fetchReplayPeak(id: string, durationMs: number): Promise<number | null> {
  const yt = await getInnertube();
  const result = await yt.actions.execute('/next', { videoId: id, client: 'WEB', parse: false });
  return replayPeak(result.data, durationMs);
}
