import { useCallback, useEffect, useState } from 'react';
import {
  flushPendingFastingResponses,
  putWearDataItem,
  sendTestFastingPrompt,
  subscribeToWatchFastingResponses,
} from '../../modules/wear-sync';
import {
  addDaysIso,
  applySunnahRoutine,
  applyWatchFastingResponse,
  loadFastingPlan,
  parseWatchFastingResponse,
  saveFastingPlan,
  setFastingDateOverride,
  shiftTimeMinutes,
  toggleWeeklyDay,
  toIsoDateLocal,
  WEAR_PATH_FASTING_CONFIG,
} from '../services/fastingService';
import { DEFAULT_FASTING_PLAN, FastingOverrideStatus, FastingPlan, Weekday } from '../types/fasting';

export function useFastingPlan() {
  const [plan, setPlan] = useState<FastingPlan>(DEFAULT_FASTING_PLAN);
  const [loaded, setLoaded] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string | null>(null);

  const persistAndSync = useCallback(async (nextPlan: FastingPlan) => {
    setPlan(nextPlan);
    await saveFastingPlan(nextPlan);
    const synced = await putWearDataItem(WEAR_PATH_FASTING_CONFIG, JSON.stringify(nextPlan));
    if (synced) {
      setSyncNotice('Plan synchronisé avec la montre');
    }
  }, []);

  useEffect(() => {
    let mounted = true;
    (async () => {
      let current = await loadFastingPlan();
      const pendingRaw = await flushPendingFastingResponses();
      let merged = false;
      for (const raw of pendingRaw) {
        const resp = parseWatchFastingResponse(raw);
        if (resp) {
          current = applyWatchFastingResponse(current, resp);
          merged = true;
        }
      }
      if (merged) {
        await saveFastingPlan(current);
      }
      if (!mounted) return;
      setPlan(current);
      setLoaded(true);
      // Ensure watch has latest fasting config on open
      putWearDataItem(WEAR_PATH_FASTING_CONFIG, JSON.stringify(current));
    })();

    const sub = subscribeToWatchFastingResponses((rawJson) => {
      const resp = parseWatchFastingResponse(rawJson);
      if (!resp) return;
      setPlan((prev) => {
        const updated = applyWatchFastingResponse(prev, resp);
        saveFastingPlan(updated);
        return updated;
      });
      setSyncNotice(
        resp.decision === 'confirmed'
          ? `Confirmé depuis la montre (${resp.date}) · Fajr & Maghrib armés`
          : `Jeûne annulé depuis la montre (${resp.date})`
      );
    });

    return () => {
      mounted = false;
      sub?.remove();
    };
  }, []);

  const setDateStatus = useCallback(
    async (isoDate: string, status: FastingOverrideStatus | null) => {
      const next = setFastingDateOverride(plan, isoDate, status);
      await persistAndSync(next);
    },
    [plan, persistAndSync]
  );

  const handleToggleWeekly = useCallback(
    async (day: Weekday) => {
      const next = toggleWeeklyDay(plan, day);
      await persistAndSync(next);
    },
    [plan, persistAndSync]
  );

  const handleToggleSunnah = useCallback(async () => {
    const next = applySunnahRoutine(plan);
    await persistAndSync(next);
  }, [plan, persistAndSync]);

  const handleShiftEveTime = useCallback(
    async (deltaMinutes: number) => {
      const next: FastingPlan = {
        ...plan,
        evePromptTime: shiftTimeMinutes(plan.evePromptTime, deltaMinutes),
        updatedAt: Date.now(),
      };
      await persistAndSync(next);
    },
    [plan, persistAndSync]
  );

  const handleSetSuhoorMinutes = useCallback(
    async (minutes: number) => {
      const next: FastingPlan = {
        ...plan,
        suhoorMinutesBeforeFajr: minutes,
        updatedAt: Date.now(),
      };
      await persistAndSync(next);
    },
    [plan, persistAndSync]
  );

  const handleTestWatchPrompt = useCallback(async () => {
    const tomorrowIso = addDaysIso(toIsoDateLocal(new Date()), 1);
    const ok = await sendTestFastingPrompt(tomorrowIso);
    setSyncNotice(
      ok
        ? 'Notification de test envoyée sur votre Galaxy Watch !'
        : 'Montre non connectée pour le test.'
    );
    return ok;
  }, []);

  return {
    plan,
    loaded,
    syncNotice,
    clearSyncNotice: () => setSyncNotice(null),
    setDateStatus,
    toggleWeekly: handleToggleWeekly,
    toggleSunnah: handleToggleSunnah,
    shiftEveTime: handleShiftEveTime,
    setSuhoorMinutes: handleSetSuhoorMinutes,
    testWatchPrompt: handleTestWatchPrompt,
  };
}
