import { describe, expect, it } from 'vitest';
import { audioRange } from './audioLibrary';

describe('local audio byte ranges', () => {
  it('supports seeking with explicit, open-ended and suffix ranges', () => {
    expect(audioRange('bytes=10-20', 100)).toEqual({ start: 10, end: 20 });
    expect(audioRange('bytes=90-', 100)).toEqual({ start: 90, end: 99 });
    expect(audioRange('bytes=98-500', 100)).toEqual({ start: 98, end: 99 });
    expect(audioRange('bytes=-7', 100)).toEqual({ start: 93, end: 99 });
  });

  it('rejects malformed or unsatisfiable ranges', () => {
    for (const header of ['bytes=-', 'bytes=-0', 'bytes=100-', 'bytes=20-10', 'bytes=1-2,3-4']) {
      expect(audioRange(header, 100)).toBeNull();
    }
    expect(audioRange('bytes=0-', 0)).toBeNull();
  });
});
