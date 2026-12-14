import React, { createContext, useContext } from 'react';
import { usePrayerWatchApp } from '../hooks/usePrayerWatchApp';

type PrayerWatchContextValue = ReturnType<typeof usePrayerWatchApp>;

const PrayerWatchContext = createContext<PrayerWatchContextValue | null>(null);

export function PrayerWatchProvider({ children }: { children: React.ReactNode }) {
  const value = usePrayerWatchApp();
  return <PrayerWatchContext.Provider value={value}>{children}</PrayerWatchContext.Provider>;
}

export function usePrayerWatch(): PrayerWatchContextValue {
  const ctx = useContext(PrayerWatchContext);
  if (!ctx) {
    throw new Error('usePrayerWatch must be used within PrayerWatchProvider');
  }
  return ctx;
}
