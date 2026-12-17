import { useCallback, useEffect, useState } from 'react';
import { PermissionsAndroid, Platform } from 'react-native';
import {
  quranDeleteFromWatch,
  quranDeleteSurah,
  quranDownloadSurah,
  quranGetState,
  quranGetWatchCatalog,
  quranJumpAyah,
  quranListDownloaded,
  quranNextAyah,
  quranPlay,
  quranPreviousAyah,
  quranSendSurahToWatch,
  quranStop,
  quranTogglePlayPause,
  quranUpdateHifz,
  QuranTransferProgressEvent,
  subscribeToQuranPlaybackState,
  subscribeToQuranTransferProgress,
  subscribeToWatchQuranCatalog,
} from '../../modules/wear-sync';
import {
  DEFAULT_QURAN_PREFS,
  loadQuranPrefs,
  QuranUserPrefs,
  saveQuranPrefs,
  toggleMemorizedInList,
} from '../services/quranService';
import {
  CachedSurahEntry,
  DEFAULT_QURAN_PLAYBACK_STATE,
  QuranHifzConfig,
  QuranPauseMode,
  QuranPlaybackState,
  ReciterId,
  SurahMeta,
} from '../types/quran';

function parseStateJson(raw: string | null): QuranPlaybackState | null {
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as Partial<QuranPlaybackState>;
    return {
      ...DEFAULT_QURAN_PLAYBACK_STATE,
      ...parsed,
    };
  } catch {
    return null;
  }
}

function parseCatalogJson(raw: string): CachedSurahEntry[] {
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as CachedSurahEntry[]) : [];
  } catch {
    return [];
  }
}

export function makeCacheKey(reciterId: string, surahNumber: number): string {
  return `${reciterId}:${surahNumber}`;
}

export function useQuranPlayer() {
  const [prefs, setPrefs] = useState<QuranUserPrefs>(DEFAULT_QURAN_PREFS);
  const [playback, setPlayback] = useState<QuranPlaybackState>(DEFAULT_QURAN_PLAYBACK_STATE);
  const [phoneCached, setPhoneCached] = useState<CachedSurahEntry[]>([]);
  const [watchCached, setWatchCached] = useState<CachedSurahEntry[]>([]);
  const [transfer, setTransfer] = useState<QuranTransferProgressEvent | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const refreshCaches = useCallback(async () => {
    const [phoneJson, watchJson] = await Promise.all([
      quranListDownloaded(),
      quranGetWatchCatalog(),
    ]);
    setPhoneCached(parseCatalogJson(phoneJson));
    setWatchCached(parseCatalogJson(watchJson));
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      const [loadedPrefs, initialStateJson] = await Promise.all([
        loadQuranPrefs(),
        quranGetState(),
      ]);
      if (!active) return;
      setPrefs(loadedPrefs);
      const parsed = parseStateJson(initialStateJson);
      if (parsed) setPlayback(parsed);
      await refreshCaches();
    })();

    const subState = subscribeToQuranPlaybackState((json) => {
      const next = parseStateJson(json);
      if (next) setPlayback(next);
    });

    const subTransfer = subscribeToQuranTransferProgress((evt) => {
      setTransfer(evt.stage === 'done' ? null : evt);
    });

    const subWatchCatalog = subscribeToWatchQuranCatalog((json) => {
      setWatchCached(parseCatalogJson(json));
    });

    return () => {
      active = false;
      subState?.remove();
      subTransfer?.remove();
      subWatchCatalog?.remove();
    };
  }, [refreshCaches]);

  const updatePrefs = useCallback((patch: Partial<QuranUserPrefs>) => {
    setPrefs((prev) => {
      const next = { ...prev, ...patch };
      saveQuranPrefs(next);
      return next;
    });
  }, []);

  const setReciterId = useCallback(
    (reciterId: ReciterId) => {
      updatePrefs({ reciterId });
      // If currently playing, immediately switch reciter on the same surah & verse
      if (playback.isActive) {
        const config = {
          surahNumber: playback.surahNumber,
          surahName: playback.surahName,
          totalAyahs: playback.totalAyahs,
          reciterId,
          fromAyah: playback.fromAyah,
          toAyah: playback.toAyah,
          startAyah: playback.currentAyah,
          repeatPerAyah: playback.repeatPerAyah,
          pauseMode: playback.pauseMode,
        };
        quranPlay(JSON.stringify(config));
      }
    },
    [playback, updatePrefs]
  );

  const toggleHideText = useCallback(() => {
    updatePrefs({ hideText: !prefs.hideText });
  }, [prefs.hideText, updatePrefs]);

  const toggleMemorized = useCallback(
    (surahNumber: number) => {
      setPrefs((prev) => {
        const next: QuranUserPrefs = {
          ...prev,
          memorizedSurahs: toggleMemorizedInList(prev.memorizedSurahs, surahNumber),
        };
        saveQuranPrefs(next);
        return next;
      });
    },
    []
  );

  const isMemorized = useCallback(
    (surahNumber: number) => prefs.memorizedSurahs.includes(surahNumber),
    [prefs.memorizedSurahs]
  );

  const playSurahLoop = useCallback(
    async (surah: SurahMeta, hifz?: Partial<QuranHifzConfig>, startAyah?: number) => {
      setStatusMessage(null);
      if (Platform.OS === 'android' && Number(Platform.Version) >= 33) {
        try {
          await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
        } catch {
          // Non-blocking
        }
      }
      const fromAyah = hifz?.fromAyah ?? 1;
      const toAyah = hifz?.toAyah ?? surah.ayahCount;
      const repeatPerAyah = hifz?.repeatPerAyah ?? 1;
      const pauseMode: QuranPauseMode = hifz?.pauseMode ?? 'none';

      const config = {
        surahNumber: surah.number,
        surahName: surah.name,
        totalAyahs: surah.ayahCount,
        reciterId: prefs.reciterId,
        fromAyah,
        toAyah,
        startAyah: startAyah ?? fromAyah,
        repeatPerAyah,
        pauseMode,
      };
      const ok = await quranPlay(JSON.stringify(config));
      if (!ok) {
        setStatusMessage('Lecteur natif indisponible sur cet environnement.');
      }
    },
    [prefs.reciterId]
  );

  const updateHifz = useCallback(
    async (fromAyah: number, toAyah: number, repeatPerAyah: number, pauseMode: QuranPauseMode) => {
      updatePrefs({ defaultRepeatPerAyah: repeatPerAyah, defaultPauseMode: pauseMode });
      await quranUpdateHifz(fromAyah, toAyah, repeatPerAyah, pauseMode);
    },
    [updatePrefs]
  );

  const downloadSurah = useCallback(
    async (surah: SurahMeta) => {
      setStatusMessage(null);
      setTransfer({
        reciterId: prefs.reciterId,
        surahNumber: surah.number,
        kind: 'download',
        stage: 'downloading',
        progress: 0.02,
      });
      const ok = await quranDownloadSurah(prefs.reciterId, surah.number, surah.ayahCount);
      setTransfer(null);
      await refreshCaches();
      setStatusMessage(
        ok
          ? `${surah.name} enregistrée hors-ligne.`
          : `Échec du téléchargement de ${surah.name}. Vérifiez votre connexion.`
      );
      return ok;
    },
    [prefs.reciterId, refreshCaches]
  );

  const deleteFromPhone = useCallback(
    async (surah: SurahMeta) => {
      await quranDeleteSurah(prefs.reciterId, surah.number);
      await refreshCaches();
      setStatusMessage(`${surah.name} supprimée du cache téléphone.`);
    },
    [prefs.reciterId, refreshCaches]
  );

  const sendToWatch = useCallback(
    async (surah: SurahMeta) => {
      setStatusMessage(null);
      setTransfer({
        reciterId: prefs.reciterId,
        surahNumber: surah.number,
        kind: 'watch',
        stage: 'downloading',
        progress: 0.05,
      });
      const ok = await quranSendSurahToWatch(prefs.reciterId, surah.number, surah.ayahCount);
      setTransfer(null);
      await refreshCaches();
      setStatusMessage(
        ok
          ? `${surah.name} envoyée sur votre Galaxy Watch.`
          : `Impossible d'envoyer ${surah.name}. Vérifiez que la montre est connectée.`
      );
      return ok;
    },
    [prefs.reciterId, refreshCaches]
  );

  const deleteFromWatch = useCallback(
    async (surah: SurahMeta) => {
      const ok = await quranDeleteFromWatch(prefs.reciterId, surah.number);
      if (!ok) {
        setStatusMessage('Montre non connectée pour supprimer le cache.');
      } else {
        setStatusMessage(`Suppression de ${surah.name} demandée sur la montre.`);
      }
    },
    [prefs.reciterId]
  );

  const isPhoneCached = useCallback(
    (surahNumber: number, reciterId: ReciterId = prefs.reciterId) =>
      phoneCached.some((e) => e.reciterId === reciterId && e.surahNumber === surahNumber),
    [phoneCached, prefs.reciterId]
  );

  const isWatchCached = useCallback(
    (surahNumber: number, reciterId: ReciterId = prefs.reciterId) =>
      watchCached.some((e) => e.reciterId === reciterId && e.surahNumber === surahNumber),
    [watchCached, prefs.reciterId]
  );

  const getPhoneCacheEntry = useCallback(
    (surahNumber: number, reciterId: ReciterId = prefs.reciterId) =>
      phoneCached.find((e) => e.reciterId === reciterId && e.surahNumber === surahNumber),
    [phoneCached, prefs.reciterId]
  );

  return {
    prefs,
    playback,
    phoneCached,
    watchCached,
    transfer,
    statusMessage,
    clearStatusMessage: () => setStatusMessage(null),
    setReciterId,
    toggleHideText,
    toggleMemorized,
    isMemorized,
    playSurahLoop,
    togglePlayPause: quranTogglePlayPause,
    stop: quranStop,
    nextAyah: quranNextAyah,
    previousAyah: quranPreviousAyah,
    jumpAyah: quranJumpAyah,
    updateHifz,
    downloadSurah,
    deleteFromPhone,
    sendToWatch,
    deleteFromWatch,
    isPhoneCached,
    isWatchCached,
    getPhoneCacheEntry,
    refreshCaches,
  };
}
