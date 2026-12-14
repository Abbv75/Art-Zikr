import {
  findNextPrayer,
  parseAladhanEntry,
  stripTimezoneTag,
  toIsoDate,
  toLocalEpochMs,
} from '../services/aladhanApi';

describe('aladhanApi helpers', () => {
  it('strips timezone suffixes from Aladhan time strings', () => {
    expect(stripTimezoneTag('05:42 (CET)')).toBe('05:42');
    expect(stripTimezoneTag('6:05 (+01)')).toBe('06:05');
    expect(stripTimezoneTag('21:18')).toBe('21:18');
  });

  it('converts DD-MM-YYYY to ISO YYYY-MM-DD', () => {
    expect(toIsoDate('14-12-2026')).toBe('2026-12-14');
  });

  it('parses an Aladhan calendar entry into PrayerDaySchedule', () => {
    const day = parseAladhanEntry({
      date: { gregorian: { date: '14-12-2026' } },
      timings: {
        Fajr: '06:48 (CET)',
        Sunrise: '08:36 (CET)',
        Dhuhr: '12:46 (CET)',
        Asr: '14:43 (CET)',
        Maghrib: '16:56 (CET)',
        Isha: '18:36 (CET)',
      },
    });

    expect(day.date).toBe('2026-12-14');
    expect(day.times.Fajr).toBe('06:48');
    expect(day.times.Isha).toBe('18:36');
    expect(day.fajr).toBe(toLocalEpochMs('2026-12-14', '06:48'));
    expect(day.isha).toBeGreaterThan(day.maghrib);
  });

  it('finds the next prayer across day boundaries', () => {
    const day1 = parseAladhanEntry({
      date: { gregorian: { date: '14-12-2026' } },
      timings: {
        Fajr: '06:48',
        Sunrise: '08:36',
        Dhuhr: '12:46',
        Asr: '14:43',
        Maghrib: '16:56',
        Isha: '18:36',
      },
    });
    const day2 = parseAladhanEntry({
      date: { gregorian: { date: '15-12-2026' } },
      timings: {
        Fajr: '06:49',
        Sunrise: '08:37',
        Dhuhr: '12:46',
        Asr: '14:44',
        Maghrib: '16:56',
        Isha: '18:37',
      },
    });

    const beforeDhuhr = toLocalEpochMs('2026-12-14', '11:00');
    expect(findNextPrayer([day1, day2], beforeDhuhr)?.name).toBe('Dhuhr');

    const afterIsha = toLocalEpochMs('2026-12-14', '22:00');
    const next = findNextPrayer([day1, day2], afterIsha);
    expect(next?.name).toBe('Fajr');
    expect(next?.date).toBe('2026-12-15');
  });
});
