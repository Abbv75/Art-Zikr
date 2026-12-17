import AsyncStorage from '@react-native-async-storage/async-storage';
import {
  DEFAULT_PRAYER_SETTINGS,
  DEFAULT_ZIKR_ITEMS,
  normalizeTapSensitivity,
  PrayerDaySchedule,
  PrayerSettings,
  ZikrItem,
  ZikrSession,
} from '../types/prayer';

const KEYS = {
  SCHEDULE: 'prayer_watch.schedule.v1',
  SETTINGS: 'prayer_watch.settings.v1',
  ZIKR_ITEMS: 'prayer_watch.zikr_items.v1',
  ZIKR_SESSIONS: 'prayer_watch.zikr_sessions.v1',
  LAST_SYNC: 'prayer_watch.last_watch_sync.v1',
} as const;

export async function loadSettings(): Promise<PrayerSettings> {
  const raw = await AsyncStorage.getItem(KEYS.SETTINGS);
  if (!raw) return DEFAULT_PRAYER_SETTINGS;
  try {
    const merged = { ...DEFAULT_PRAYER_SETTINGS, ...JSON.parse(raw) };
    return {
      ...merged,
      tapSensitivity: normalizeTapSensitivity(merged.tapSensitivity),
    };
  } catch {
    return DEFAULT_PRAYER_SETTINGS;
  }
}

export async function saveSettings(settings: PrayerSettings): Promise<void> {
  await AsyncStorage.setItem(KEYS.SETTINGS, JSON.stringify(settings));
}

export async function loadSchedule(): Promise<PrayerDaySchedule[]> {
  const raw = await AsyncStorage.getItem(KEYS.SCHEDULE);
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export async function saveSchedule(days: PrayerDaySchedule[]): Promise<void> {
  await AsyncStorage.setItem(KEYS.SCHEDULE, JSON.stringify(days));
}

export async function loadZikrItems(): Promise<ZikrItem[]> {
  const raw = await AsyncStorage.getItem(KEYS.ZIKR_ITEMS);
  if (!raw) return DEFAULT_ZIKR_ITEMS;
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) && parsed.length > 0 ? parsed : DEFAULT_ZIKR_ITEMS;
  } catch {
    return DEFAULT_ZIKR_ITEMS;
  }
}

export async function saveZikrItems(items: ZikrItem[]): Promise<void> {
  await AsyncStorage.setItem(KEYS.ZIKR_ITEMS, JSON.stringify(items));
}

export async function loadZikrSessions(): Promise<ZikrSession[]> {
  const raw = await AsyncStorage.getItem(KEYS.ZIKR_SESSIONS);
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export async function appendZikrSession(session: ZikrSession): Promise<ZikrSession[]> {
  const existing = await loadZikrSessions();
  const deduped = existing.filter((item) => item.id !== session.id);
  const next = [session, ...deduped].sort((a, b) => b.endedAt - a.endedAt).slice(0, 500);
  await AsyncStorage.setItem(KEYS.ZIKR_SESSIONS, JSON.stringify(next));
  return next;
}

export async function loadLastWatchSync(): Promise<number | null> {
  const raw = await AsyncStorage.getItem(KEYS.LAST_SYNC);
  return raw ? Number(raw) : null;
}

export async function saveLastWatchSync(timestamp: number): Promise<void> {
  await AsyncStorage.setItem(KEYS.LAST_SYNC, String(timestamp));
}
