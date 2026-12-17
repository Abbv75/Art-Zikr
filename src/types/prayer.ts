export type PrayerName = 'Fajr' | 'Sunrise' | 'Dhuhr' | 'Asr' | 'Maghrib' | 'Isha';

export interface PrayerDaySchedule {
  /** ISO date string YYYY-MM-DD */
  date: string;
  /** Epoch milliseconds for each prayer on this date (local timezone from Aladhan) */
  fajr: number;
  sunrise: number;
  dhuhr: number;
  asr: number;
  maghrib: number;
  isha: number;
  /** Formatted HH:mm strings for display */
  times: Record<PrayerName, string>;
}

export type LocationMode = 'gps' | 'city';
/** Continuous IMU tap sensitivity level from 1 (very firm) to 100 (very light) */
export type TapSensitivityLevel = number;

export function normalizeTapSensitivity(value: unknown, fallback = 60): number {
  if (typeof value === 'number' && Number.isFinite(value)) {
    return Math.min(100, Math.max(1, Math.round(value)));
  }
  if (typeof value === 'string') {
    const trimmed = value.trim().toLowerCase();
    if (trimmed === 'low') return 25;
    if (trimmed === 'medium') return 60;
    if (trimmed === 'high') return 90;
    const parsed = Number(trimmed);
    if (Number.isFinite(parsed)) {
      return Math.min(100, Math.max(1, Math.round(parsed)));
    }
  }
  return fallback;
}

export type AlertablePrayerName = 'Fajr' | 'Dhuhr' | 'Asr' | 'Maghrib' | 'Isha';

export interface PrayerSettings {
  locationMode: LocationMode;
  city: string;
  country: string;
  latitude: number | null;
  longitude: number | null;
  /** Aladhan calculation method ID (e.g. 12 = UOIF, 3 = MWL, 2 = ISNA, 4 = Umm Al-Qura, 5 = Egypt) */
  methodId: number;
  /** 0 = Shafi'i / Maliki / Hanbali, 1 = Hanafi */
  school: 0 | 1;
  /** Reminder minutes before each prayer (0 = disabled, 5/10/15 etc.) */
  reminderMinutesBefore: number;
  /** Continuous sensitivity level (1..100) for IMU finger-tap detection on the watch */
  tapSensitivity: TapSensitivityLevel;
  /** Whether the watch detects if user is still asleep after prayer and rings an alarm */
  sleepWakeEnabled: boolean;
  /** Delay in minutes after prayer time before checking sleep and ringing (default 20) */
  sleepWakeDelayMinutes: number;
  /** Which prayers trigger the sleep-wake check */
  sleepWakePrayers: AlertablePrayerName[];
}

export interface ZikrItem {
  id: string;
  label: string;
  arabic: string;
  /** 0 means unlimited / free mode */
  defaultTarget: number;
}

export type ZikrInputSource = 'touch' | 'sensor' | 'mixed';

export interface ZikrSession {
  id: string;
  zikrId: string;
  zikrLabel: string;
  count: number;
  target: number;
  source: ZikrInputSource;
  startedAt: number;
  endedAt: number;
}

export interface WatchPrayerPayload {
  updatedAt: number;
  locationLabel: string;
  reminderMinutesBefore: number;
  sleepWakeEnabled: boolean;
  sleepWakeDelayMinutes: number;
  sleepWakePrayers: AlertablePrayerName[];
  days: PrayerDaySchedule[];
}

export interface WatchZikrConfigPayload {
  updatedAt: number;
  tapSensitivity: TapSensitivityLevel;
  items: ZikrItem[];
}

export const DEFAULT_ZIKR_ITEMS: ZikrItem[] = [
  { id: 'subhanallah', label: 'SubhanAllah', arabic: 'سبحان الله', defaultTarget: 33 },
  { id: 'alhamdulillah', label: 'Alhamdulillah', arabic: 'الحمد لله', defaultTarget: 33 },
  { id: 'allahuakbar', label: 'Allahu Akbar', arabic: 'الله أكبر', defaultTarget: 33 },
];

export const DEFAULT_PRAYER_SETTINGS: PrayerSettings = {
  locationMode: 'city',
  city: 'Paris',
  country: 'France',
  latitude: 48.8566,
  longitude: 2.3522,
  methodId: 12,
  school: 0,
  reminderMinutesBefore: 10,
  tapSensitivity: 60,
  sleepWakeEnabled: true,
  sleepWakeDelayMinutes: 20,
  sleepWakePrayers: ['Fajr'],
};

export const ALADHAN_METHODS: Array<{ id: number; name: string }> = [
  { id: 12, name: 'UOIF (France)' },
  { id: 3, name: 'Muslim World League (MWL)' },
  { id: 2, name: 'ISNA (Amérique du Nord)' },
  { id: 4, name: 'Umm Al-Qura (La Mecque)' },
  { id: 5, name: 'Autorité Égyptienne' },
  { id: 1, name: 'Université de Karachi' },
];
