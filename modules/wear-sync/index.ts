import { EventSubscription, requireOptionalNativeModule } from 'expo-modules-core';

interface WearSyncNativeModule {
  getConnectedWatchName(): Promise<string | null>;
  putDataItem(path: string, jsonPayload: string): Promise<boolean>;
  flushPendingSessions(): Promise<string[]>;
  addListener(eventName: 'onZikrSessionReceived', listener: (event: { payload: string }) => void): EventSubscription;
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
