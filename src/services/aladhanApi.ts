import { PrayerDaySchedule, PrayerName, PrayerSettings } from '../types/prayer';

export interface AladhanCalendarEntry {
  timings: Record<string, string>;
  date: {
    gregorian: {
      date: string; // DD-MM-YYYY
    };
  };
  meta?: {
    timezone?: string;
  };
}

export interface AladhanCalendarResponse {
  code: number;
  status: string;
  data: AladhanCalendarEntry[];
}

const PRAYER_NAMES: PrayerName[] = ['Fajr', 'Sunrise', 'Dhuhr', 'Asr', 'Maghrib', 'Isha'];

/** Remove trailing timezone annotations like "05:42 (CET)" -> "05:42". */
export function stripTimezoneTag(rawTime: string): string {
  const match = rawTime.trim().match(/^(\d{1,2}:\d{2})/);
  if (!match) {
    throw new Error(`Invalid prayer time format: "${rawTime}"`);
  }
  const [hours, minutes] = match[1].split(':');
  return `${hours.padStart(2, '0')}:${minutes}`;
}

/** Convert DD-MM-YYYY to YYYY-MM-DD. */
export function toIsoDate(gregorianDate: string): string {
  const parts = gregorianDate.trim().split('-');
  if (parts.length !== 3) {
    throw new Error(`Invalid Gregorian date format: "${gregorianDate}"`);
  }
  const [day, month, year] = parts;
  return `${year}-${month.padStart(2, '0')}-${day.padStart(2, '0')}`;
}

/** Convert YYYY-MM-DD and HH:mm to epoch milliseconds in the device's local wall-clock timezone. */
export function toLocalEpochMs(isoDate: string, hhmm: string): number {
  const [year, month, day] = isoDate.split('-').map(Number);
  const [hour, minute] = hhmm.split(':').map(Number);
  return new Date(year, month - 1, day, hour, minute, 0, 0).getTime();
}

export function parseAladhanEntry(entry: AladhanCalendarEntry): PrayerDaySchedule {
  const isoDate = toIsoDate(entry.date.gregorian.date);
  const times = {} as Record<PrayerName, string>;

  for (const name of PRAYER_NAMES) {
    const raw = entry.timings[name];
    if (!raw) {
      throw new Error(`Missing timing for ${name} on ${isoDate}`);
    }
    times[name] = stripTimezoneTag(raw);
  }

  return {
    date: isoDate,
    fajr: toLocalEpochMs(isoDate, times.Fajr),
    sunrise: toLocalEpochMs(isoDate, times.Sunrise),
    dhuhr: toLocalEpochMs(isoDate, times.Dhuhr),
    asr: toLocalEpochMs(isoDate, times.Asr),
    maghrib: toLocalEpochMs(isoDate, times.Maghrib),
    isha: toLocalEpochMs(isoDate, times.Isha),
    times,
  };
}

async function fetchMonthCalendar(
  year: number,
  month: number,
  settings: PrayerSettings,
  fetchImpl: typeof fetch = fetch
): Promise<PrayerDaySchedule[]> {
  const baseParams = new URLSearchParams({
    method: String(settings.methodId),
    school: String(settings.school),
  });

  let url: string;
  if (settings.locationMode === 'gps' && settings.latitude != null && settings.longitude != null) {
    baseParams.set('latitude', String(settings.latitude));
    baseParams.set('longitude', String(settings.longitude));
    url = `https://api.aladhan.com/v1/calendar/${year}/${month}?${baseParams.toString()}`;
  } else {
    baseParams.set('city', settings.city.trim() || 'Paris');
    baseParams.set('country', settings.country.trim() || 'France');
    url = `https://api.aladhan.com/v1/calendarByCity/${year}/${month}?${baseParams.toString()}`;
  }

  const response = await fetchImpl(url);
  if (!response.ok) {
    throw new Error(`Aladhan API error (${response.status})`);
  }
  const payload = (await response.json()) as AladhanCalendarResponse;
  if (payload.code !== 200 || !Array.isArray(payload.data)) {
    throw new Error(`Unexpected Aladhan response: ${payload.status}`);
  }
  return payload.data.map(parseAladhanEntry);
}

/**
 * Fetch rolling 30+ days of prayer schedules starting from today (current month + next month)
 * so both the phone and Galaxy Watch 5 can work offline reliably.
 */
export async function fetchRollingPrayerSchedule(
  settings: PrayerSettings,
  referenceDate: Date = new Date(),
  fetchImpl: typeof fetch = fetch
): Promise<PrayerDaySchedule[]> {
  const year1 = referenceDate.getFullYear();
  const month1 = referenceDate.getMonth() + 1;
  const nextMonthDate = new Date(year1, month1, 1);
  const year2 = nextMonthDate.getFullYear();
  const month2 = nextMonthDate.getMonth() + 1;

  const [currentMonthDays, nextMonthDays] = await Promise.all([
    fetchMonthCalendar(year1, month1, settings, fetchImpl),
    fetchMonthCalendar(year2, month2, settings, fetchImpl),
  ]);

  const todayIso = `${year1}-${String(month1).padStart(2, '0')}-${String(referenceDate.getDate()).padStart(2, '0')}`;
  return [...currentMonthDays, ...nextMonthDays]
    .filter((day) => day.date >= todayIso)
    .slice(0, 35);
}

/** Find the next upcoming prayer from a schedule list. */
export function findNextPrayer(
  days: PrayerDaySchedule[],
  nowMs: number = Date.now()
): { name: PrayerName; timeMs: number; timeLabel: string; date: string } | null {
  const orderedPrayers: Array<{ key: keyof Pick<PrayerDaySchedule, 'fajr' | 'sunrise' | 'dhuhr' | 'asr' | 'maghrib' | 'isha'>; name: PrayerName }> = [
    { key: 'fajr', name: 'Fajr' },
    { key: 'sunrise', name: 'Sunrise' },
    { key: 'dhuhr', name: 'Dhuhr' },
    { key: 'asr', name: 'Asr' },
    { key: 'maghrib', name: 'Maghrib' },
    { key: 'isha', name: 'Isha' },
  ];

  for (const day of days) {
    for (const item of orderedPrayers) {
      const epoch = day[item.key];
      if (epoch > nowMs) {
        return {
          name: item.name,
          timeMs: epoch,
          timeLabel: day.times[item.name],
          date: day.date,
        };
      }
    }
  }
  return null;
}
