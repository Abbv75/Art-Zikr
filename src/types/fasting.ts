export type Weekday = 1 | 2 | 3 | 4 | 5 | 6 | 7; // ISO: 1 = Lundi ... 7 = Dimanche

export type FastingOverrideStatus = 'planned' | 'confirmed' | 'skipped';
export type FastingResolvedStatus = 'none' | FastingOverrideStatus;

export interface FastingPlan {
  /** ISO weekdays (1=Mon .. 7=Sun) for recurring weekly routines */
  weeklyDays: Weekday[];
  /** Explicit per-date status keyed by YYYY-MM-DD (overrides weekly routine) */
  dateOverrides: Record<string, FastingOverrideStatus>;
  /** Local wall-clock HH:mm on the evening BEFORE a planned fasting day */
  evePromptTime: string;
  /** Reminder before Fajr for Suhoor (0 = disabled, 15/30/45/60) */
  suhoorMinutesBeforeFajr: number;
  /** Snooze delay in minutes when tapping "Plus tard" on the watch */
  snoozeMinutes: number;
  updatedAt: number;
}

export interface WatchFastingResponse {
  /** YYYY-MM-DD of the fasting day */
  date: string;
  decision: 'confirmed' | 'skipped';
  respondedAt: number;
}

export const DEFAULT_FASTING_PLAN: FastingPlan = {
  weeklyDays: [],
  dateOverrides: {},
  evePromptTime: '21:00',
  suhoorMinutesBeforeFajr: 30,
  snoozeMinutes: 30,
  updatedAt: 0,
};

export const WEEKDAY_LABELS: Array<{ day: Weekday; short: string; full: string }> = [
  { day: 1, short: 'Lun', full: 'Lundi' },
  { day: 2, short: 'Mar', full: 'Mardi' },
  { day: 3, short: 'Mer', full: 'Mercredi' },
  { day: 4, short: 'Jeu', full: 'Jeudi' },
  { day: 5, short: 'Ven', full: 'Vendredi' },
  { day: 6, short: 'Sam', full: 'Samedi' },
  { day: 7, short: 'Dim', full: 'Dimanche' },
];
