import {
  flushPendingWatchSessions,
  getConnectedWatchName,
  putWearDataItem,
  subscribeToWatchZikrSessions,
} from '../../modules/wear-sync';
import {
  PrayerDaySchedule,
  PrayerSettings,
  WatchPrayerPayload,
  WatchZikrConfigPayload,
  ZikrItem,
  ZikrSession,
} from '../types/prayer';
import { appendZikrSession, saveLastWatchSync } from './storage';

export const WEAR_PATHS = {
  PRAYER_SCHEDULE: '/prayer/schedule',
  ZIKR_CONFIG: '/zikr/config',
} as const;

export async function checkWatchConnection(): Promise<string | null> {
  try {
    return await getConnectedWatchName();
  } catch {
    return null;
  }
}

export async function syncPrayerScheduleToWatch(
  days: PrayerDaySchedule[],
  settings: PrayerSettings
): Promise<boolean> {
  const locationLabel =
    settings.locationMode === 'gps' ? 'Position GPS' : `${settings.city}, ${settings.country}`;
  const payload: WatchPrayerPayload = {
    updatedAt: Date.now(),
    locationLabel,
    reminderMinutesBefore: settings.reminderMinutesBefore,
    sleepWakeEnabled: settings.sleepWakeEnabled,
    sleepWakeDelayMinutes: settings.sleepWakeDelayMinutes,
    sleepWakePrayers: settings.sleepWakePrayers,
    days,
  };
  const ok = await putWearDataItem(WEAR_PATHS.PRAYER_SCHEDULE, JSON.stringify(payload));
  if (ok) {
    await saveLastWatchSync(Date.now());
  }
  return ok;
}

export async function syncZikrConfigToWatch(
  items: ZikrItem[],
  settings: PrayerSettings
): Promise<boolean> {
  const payload: WatchZikrConfigPayload = {
    updatedAt: Date.now(),
    tapSensitivity: settings.tapSensitivity,
    items,
  };
  return putWearDataItem(WEAR_PATHS.ZIKR_CONFIG, JSON.stringify(payload));
}

export async function syncAllToWatch(
  days: PrayerDaySchedule[],
  items: ZikrItem[],
  settings: PrayerSettings
): Promise<{ prayerSynced: boolean; zikrSynced: boolean }> {
  const prayerSynced = await syncPrayerScheduleToWatch(days, settings);
  const zikrSynced = await syncZikrConfigToWatch(items, settings);
  return { prayerSynced, zikrSynced };
}

export function parseZikrSessionPayload(rawJson: string): ZikrSession | null {
  try {
    const parsed = JSON.parse(rawJson) as Partial<ZikrSession>;
    if (!parsed.id || !parsed.zikrId || typeof parsed.count !== 'number') {
      return null;
    }
    return {
      id: String(parsed.id),
      zikrId: String(parsed.zikrId),
      zikrLabel: String(parsed.zikrLabel ?? parsed.zikrId),
      count: parsed.count,
      target: typeof parsed.target === 'number' ? parsed.target : 0,
      source: parsed.source ?? 'mixed',
      startedAt: typeof parsed.startedAt === 'number' ? parsed.startedAt : Date.now(),
      endedAt: typeof parsed.endedAt === 'number' ? parsed.endedAt : Date.now(),
    };
  } catch {
    return null;
  }
}

export async function ingestPendingWatchSessions(): Promise<ZikrSession[]> {
  const rawPayloads = await flushPendingWatchSessions();
  let latest: ZikrSession[] = [];
  for (const raw of rawPayloads) {
    const session = parseZikrSessionPayload(raw);
    if (session) {
      latest = await appendZikrSession(session);
    }
  }
  return latest;
}

export function listenToWatchSessions(onSession: (sessions: ZikrSession[]) => void): () => void {
  const subscription = subscribeToWatchZikrSessions(async (rawJson) => {
    const session = parseZikrSessionPayload(rawJson);
    if (!session) return;
    const updated = await appendZikrSession(session);
    onSession(updated);
  });

  return () => {
    subscription?.remove();
  };
}
