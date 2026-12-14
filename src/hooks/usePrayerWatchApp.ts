import { useCallback, useEffect, useState } from 'react';
import * as Location from 'expo-location';
import {
  DEFAULT_PRAYER_SETTINGS,
  DEFAULT_ZIKR_ITEMS,
  PrayerDaySchedule,
  PrayerSettings,
  ZikrItem,
  ZikrSession,
} from '../types/prayer';
import { fetchRollingPrayerSchedule } from '../services/aladhanApi';
import {
  loadLastWatchSync,
  loadSchedule,
  loadSettings,
  loadZikrItems,
  loadZikrSessions,
  saveSchedule,
  saveSettings,
  saveZikrItems,
} from '../services/storage';
import {
  checkWatchConnection,
  ingestPendingWatchSessions,
  listenToWatchSessions,
  syncAllToWatch,
  syncZikrConfigToWatch,
} from '../services/watchBridge';

export function usePrayerWatchApp() {
  const [settings, setSettings] = useState<PrayerSettings>(DEFAULT_PRAYER_SETTINGS);
  const [schedule, setSchedule] = useState<PrayerDaySchedule[]>([]);
  const [zikrItems, setZikrItems] = useState<ZikrItem[]>(DEFAULT_ZIKR_ITEMS);
  const [zikrSessions, setZikrSessions] = useState<ZikrSession[]>([]);
  const [watchName, setWatchName] = useState<string | null>(null);
  const [lastSyncAt, setLastSyncAt] = useState<number | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isSyncing, setIsSyncing] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const refreshConnection = useCallback(async () => {
    const name = await checkWatchConnection();
    setWatchName(name);
    return name;
  }, []);

  const refreshSchedules = useCallback(
    async (activeSettings: PrayerSettings = settings, pushToWatch = true) => {
      setIsSyncing(true);
      setErrorMessage(null);
      try {
        let resolvedSettings = { ...activeSettings };
        if (resolvedSettings.locationMode === 'gps') {
          const perm = await Location.requestForegroundPermissionsAsync();
          if (perm.status !== 'granted') {
            throw new Error('Permission GPS refusée. Passez en mode ville ou autorisez la localisation.');
          }
          const pos = await Location.getCurrentPositionAsync({
            accuracy: Location.Accuracy.Balanced,
          });
          resolvedSettings = {
            ...resolvedSettings,
            latitude: pos.coords.latitude,
            longitude: pos.coords.longitude,
          };
          setSettings(resolvedSettings);
          await saveSettings(resolvedSettings);
        }

        const days = await fetchRollingPrayerSchedule(resolvedSettings);
        setSchedule(days);
        await saveSchedule(days);

        if (pushToWatch) {
          const { prayerSynced } = await syncAllToWatch(days, zikrItems, resolvedSettings);
          if (prayerSynced) {
            const syncTs = Date.now();
            setLastSyncAt(syncTs);
          }
        }
      } catch (err) {
        setErrorMessage(err instanceof Error ? err.message : 'Erreur de chargement des horaires');
      } finally {
        setIsSyncing(false);
        await refreshConnection();
      }
    },
    [refreshConnection, settings, zikrItems]
  );

  useEffect(() => {
    let mounted = true;
    (async () => {
      const [savedSettings, savedSchedule, savedItems, savedSessions, savedSync] =
        await Promise.all([
          loadSettings(),
          loadSchedule(),
          loadZikrItems(),
          loadZikrSessions(),
          loadLastWatchSync(),
        ]);

      if (!mounted) return;
      setSettings(savedSettings);
      setSchedule(savedSchedule);
      setZikrItems(savedItems);
      setZikrSessions(savedSessions);
      setLastSyncAt(savedSync);
      setIsLoading(false);

      await refreshConnection();
      const flushed = await ingestPendingWatchSessions();
      if (mounted && flushed.length > 0) {
        setZikrSessions(flushed);
      }

      if (savedSchedule.length === 0) {
        await refreshSchedules(savedSettings, true);
      }
    })();

    const unsubscribe = listenToWatchSessions((updatedSessions) => {
      if (mounted) {
        setZikrSessions(updatedSessions);
      }
    });

    return () => {
      mounted = false;
      unsubscribe();
    };
  }, []);

  const updateSettings = useCallback(
    async (next: PrayerSettings, refetchSchedule = false) => {
      setSettings(next);
      await saveSettings(next);
      if (refetchSchedule) {
        await refreshSchedules(next, true);
      } else {
        await syncAllToWatch(schedule, zikrItems, next);
        setLastSyncAt(Date.now());
      }
    },
    [refreshSchedules, schedule, zikrItems]
  );

  const updateZikrItems = useCallback(
    async (nextItems: ZikrItem[]) => {
      setZikrItems(nextItems);
      await saveZikrItems(nextItems);
      await syncZikrConfigToWatch(nextItems, settings);
    },
    [settings]
  );

  const forceWatchSync = useCallback(async () => {
    setIsSyncing(true);
    try {
      await refreshConnection();
      const { prayerSynced, zikrSynced } = await syncAllToWatch(schedule, zikrItems, settings);
      if (prayerSynced || zikrSynced) {
        setLastSyncAt(Date.now());
      }
      const flushed = await ingestPendingWatchSessions();
      if (flushed.length > 0) {
        setZikrSessions(flushed);
      }
    } finally {
      setIsSyncing(false);
    }
  }, [refreshConnection, schedule, settings, zikrItems]);

  return {
    settings,
    schedule,
    zikrItems,
    zikrSessions,
    watchName,
    lastSyncAt,
    isLoading,
    isSyncing,
    errorMessage,
    refreshSchedules,
    updateSettings,
    updateZikrItems,
    forceWatchSync,
  };
}
