import { expect, it } from '@jest/globals';
import { hasRecordedTime } from './labor';

// grashjs/cmms c5f86bc3: the "time required on completion" check in canComplete().
it('counts manually added time entries, not only timers', () => {
  expect(hasRecordedTime([{ duration: 3600 }])).toBe(true);
});

it('ignores entries with no duration', () => {
  expect(hasRecordedTime([])).toBe(false);
  expect(hasRecordedTime([{ duration: 0 }])).toBe(false);
});
