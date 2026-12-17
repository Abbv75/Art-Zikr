import { EventSubscription, requireOptionalNativeModule } from 'expo-modules-core';

export interface QuranTransferProgressEvent {
  reciterId: string;
  surahNumber: number;
  kind: 'download' | 'watch';
  stage: 'downloading' | 'sending' | 'done';
  progress: number;
}

interface WearSyncNativeModule {
  getConnectedWatchName(): Promise<string | null>;
  putDataItem(path: string, jsonPayload: string): Promise<boolean>;
  flushPendingSessions(): Promise<string[]>;
  quranPlay(configJson: string): Promise<boolean>;
  quranTogglePlayPause(): Promise<boolean>;
  quranStop(): Promise<boolean>;
  quranNextAyah(): Promise<boolean>;
  quranPreviousAyah(): Promise<boolean>;
  quranJumpAyah(ayah: number): Promise<boolean>;
  quranUpdateHifz(
    fromAyah: number,
    toAyah: number,
    repeatPerAyah: number,
    pauseMode: string
  ): Promise<boolean>;
  quranGetState(): Promise<string>;
  quranListDownloaded(): Promise<string>;
  quranDownloadSurah(reciterId: string, surahNumber: number, totalAyahs: number): Promise<boolean>;
  quranDeleteSurah(reciterId: string, surahNumber: number): Promise<boolean>;
  quranSendSurahToWatch(reciterId: string, surahNumber: number, totalAyahs: number): Promise<boolean>;
  quranGetWatchCatalog(): Promise<string>;
  quranDeleteFromWatch(reciterId: string, surahNumber: number): Promise<boolean>;
  flushPendingFastingResponses(): Promise<string[]>;
  sendTestFastingPrompt(targetDateIso: string): Promise<boolean>;
  addListener(
    eventName: 'onZikrSessionReceived',
    listener: (event: { payload: string }) => void
  ): EventSubscription;
  addListener(
    eventName: 'onQuranPlaybackState',
    listener: (event: { payload: string }) => void
  ): EventSubscription;
  addListener(
    eventName: 'onQuranTransferProgress',
    listener: (event: QuranTransferProgressEvent) => void
  ): EventSubscription;
  addListener(
    eventName: 'onWatchQuranCatalogUpdated',
    listener: (event: { payload: string }) => void
  ): EventSubscription;
  addListener(
    eventName: 'onFastingResponseReceived',
    listener: (event: { payload: string }) => void
  ): EventSubscription;
}

const WearSyncNative = requireOptionalNativeModule<WearSyncNativeModule>('WearSync');

export async function getConnectedWatchName(): Promise<string | null> {
  if (!WearSyncNative) return null;
  return WearSyncNative.getConnectedWatchName();
}

export async function putWearDataItem(path: string, jsonPayload: string): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.putDataItem(path, jsonPayload);
}

export async function flushPendingWatchSessions(): Promise<string[]> {
  if (!WearSyncNative) return [];
  return WearSyncNative.flushPendingSessions();
}

export function subscribeToWatchZikrSessions(
  listener: (jsonPayload: string) => void
): EventSubscription | null {
  if (!WearSyncNative) return null;
  return WearSyncNative.addListener('onZikrSessionReceived', (event) => {
    if (event?.payload) {
      listener(event.payload);
    }
  });
}

// --- Quran Native Playback & Offline Cache ---

export async function quranPlay(configJson: string): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranPlay(configJson);
}

export async function quranTogglePlayPause(): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranTogglePlayPause();
}

export async function quranStop(): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranStop();
}

export async function quranNextAyah(): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranNextAyah();
}

export async function quranPreviousAyah(): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranPreviousAyah();
}

export async function quranJumpAyah(ayah: number): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranJumpAyah(ayah);
}

export async function quranUpdateHifz(
  fromAyah: number,
  toAyah: number,
  repeatPerAyah: number,
  pauseMode: string
): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranUpdateHifz(fromAyah, toAyah, repeatPerAyah, pauseMode);
}

export async function quranGetState(): Promise<string | null> {
  if (!WearSyncNative) return null;
  return WearSyncNative.quranGetState();
}

export async function quranListDownloaded(): Promise<string> {
  if (!WearSyncNative) return '[]';
  return WearSyncNative.quranListDownloaded();
}

export async function quranDownloadSurah(
  reciterId: string,
  surahNumber: number,
  totalAyahs: number
): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranDownloadSurah(reciterId, surahNumber, totalAyahs);
}

export async function quranDeleteSurah(reciterId: string, surahNumber: number): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranDeleteSurah(reciterId, surahNumber);
}

export async function quranSendSurahToWatch(
  reciterId: string,
  surahNumber: number,
  totalAyahs: number
): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranSendSurahToWatch(reciterId, surahNumber, totalAyahs);
}

export async function quranGetWatchCatalog(): Promise<string> {
  if (!WearSyncNative) return '[]';
  return WearSyncNative.quranGetWatchCatalog();
}

export async function quranDeleteFromWatch(
  reciterId: string,
  surahNumber: number
): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.quranDeleteFromWatch(reciterId, surahNumber);
}

export function subscribeToQuranPlaybackState(
  listener: (jsonPayload: string) => void
): EventSubscription | null {
  if (!WearSyncNative) return null;
  return WearSyncNative.addListener('onQuranPlaybackState', (event) => {
    if (event?.payload) {
      listener(event.payload);
    }
  });
}

export function subscribeToQuranTransferProgress(
  listener: (event: QuranTransferProgressEvent) => void
): EventSubscription | null {
  if (!WearSyncNative) return null;
  return WearSyncNative.addListener('onQuranTransferProgress', listener);
}

export function subscribeToWatchQuranCatalog(
  listener: (jsonPayload: string) => void
): EventSubscription | null {
  if (!WearSyncNative) return null;
  return WearSyncNative.addListener('onWatchQuranCatalogUpdated', (event) => {
    if (event?.payload) {
      listener(event.payload);
    }
  });
}

// --- Fasting Sync & Watch Test Prompt ---

export async function flushPendingFastingResponses(): Promise<string[]> {
  if (!WearSyncNative) return [];
  return WearSyncNative.flushPendingFastingResponses();
}

export async function sendTestFastingPrompt(targetDateIso: string): Promise<boolean> {
  if (!WearSyncNative) return false;
  return WearSyncNative.sendTestFastingPrompt(targetDateIso);
}

export function subscribeToWatchFastingResponses(
  listener: (jsonPayload: string) => void
): EventSubscription | null {
  if (!WearSyncNative) return null;
  return WearSyncNative.addListener('onFastingResponseReceived', (event) => {
    if (event?.payload) {
      listener(event.payload);
    }
  });
}
