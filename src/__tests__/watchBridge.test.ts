jest.mock('../../modules/wear-sync', () => ({
  getConnectedWatchName: jest.fn(),
  putWearDataItem: jest.fn(),
  flushPendingWatchSessions: jest.fn(),
  subscribeToWatchZikrSessions: jest.fn(),
}));

jest.mock('@react-native-async-storage/async-storage', () => ({
  getItem: jest.fn(),
  setItem: jest.fn(),
}));

import { parseZikrSessionPayload } from '../services/watchBridge';

describe('watchBridge payload parsing', () => {
  it('parses valid Zikr session JSON sent by the watch', () => {
    const raw = JSON.stringify({
      id: 'sess-1',
      zikrId: 'subhanallah',
      zikrLabel: 'SubhanAllah',
      count: 33,
      target: 33,
      source: 'sensor',
      startedAt: 1700000000000,
      endedAt: 1700000060000,
    });
    const parsed = parseZikrSessionPayload(raw);
    expect(parsed).not.toBeNull();
    expect(parsed?.count).toBe(33);
    expect(parsed?.source).toBe('sensor');
  });

  it('returns null for malformed or incomplete payloads', () => {
    expect(parseZikrSessionPayload('not-json')).toBeNull();
    expect(parseZikrSessionPayload(JSON.stringify({ id: '1' }))).toBeNull();
  });
});
