import { expect, test } from 'vitest';
import { bestPartStart, replayPeak } from './bestPart';

test('starts just before a repeated chorus when no replay curve is available', () => {
  const lines = [
    { timeMs: 1000, text: 'First verse' }, { timeMs: 34_000, text: 'This is the chorus' },
    { timeMs: 44_000, text: 'Second verse' }, { timeMs: 58_000, text: 'This is the chorus!' },
  ];
  expect(bestPartStart(null, lines, 120_000)).toBe(33_750);
  expect(bestPartStart(null, lines, 59_000)).toBeNull();
  expect(bestPartStart(null, lines.slice(0, 3), 120_000)).toBeNull();
});

test('looks for a replay peak above the surrounding trend instead of the intro', () => {
  const markers = Array.from({ length: 60 }, (_, i) => ({
    startMillis: String(i * 3000), durationMillis: '3000', intensityScoreNormalized: i < 3 ? 1 : i >= 20 && i <= 23 ? 0.75 : 0.2,
  }));
  const data = { frameworkUpdates: { macroMarkersListEntity: { markersList: { markerType: 'MARKER_TYPE_HEATMAP', markers } } } };
  expect(replayPeak(data, 180_000)).toBe(60_000);
  expect(replayPeak({}, 180_000)).toBeNull();
});
