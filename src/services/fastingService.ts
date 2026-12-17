import AsyncStorage from '@react-native-async-storage/async-storage';
import {
  DEFAULT_FASTING_PLAN,
  FastingOverrideStatus,
  FastingPlan,
  FastingResolvedStatus,
  WatchFastingResponse,
  Weekday,
} from '../types/fasting';

const STORAGE_KEY_FASTING_PLAN = '@prayerwatch/fasting_plan_v1';
export const WEAR_PATH_FASTING_CONFIG = '/fasting/config';

export function toIsoDateLocal(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function addDaysIso(isoDate: string, deltaDays: number): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  const dt = new Date(y, m - 1, d + deltaDays);
  return toIsoDateLocal(dt);
}

/** Returns ISO weekday 1 (Monday) .. 7 (Sunday) for YYYY-MM-DD. */
export function getIsoWeekday(isoDate: string): Weekday {
  const [y, m, d] = isoDate.split('-').map(Number);
  const jsDay = new Date(y, m - 1, d).getDay(); // 0=Sun..6=Sat
  return (jsDay === 0 ? 7 : jsDay) as Weekday;
}

export function resolveFastingDay(
  isoDate: string,
  plan: FastingPlan
): { status: FastingResolvedStatus; source: 'override' | 'weekly' | 'none' } {
  const override = plan.dateOverrides[isoDate];
  if (override) {
    return { status: override, source: 'override' };
  }
  const weekday = getIsoWeekday(isoDate);
  if (plan.weeklyDays.includes(weekday)) {
    return { status: 'planned', source: 'weekly' };
  }
  return { status: 'none', source: 'none' };
}

export function toggleWeeklyDay(plan: FastingPlan, day: Weekday): FastingPlan {
  const exists = plan.weeklyDays.includes(day);
  const nextDays = exists
    ? plan.weeklyDays.filter((d) => d !== day)
    : [...plan.weeklyDays, day].sort((a, b) => a - b);
  return {
    ...plan,
    weeklyDays: nextDays,
    updatedAt: Date.now(),
  };
}

export function applySunnahRoutine(plan: FastingPlan): FastingPlan {
  const isAlreadySunnah =
    plan.weeklyDays.length === 2 && plan.weeklyDays.includes(1) && plan.weeklyDays.includes(4);
  return {
    ...plan,
    weeklyDays: isAlreadySunnah ? [] : [1, 4],
    updatedAt: Date.now(),
  };
}

export function setFastingDateOverride(
  plan: FastingPlan,
  isoDate: string,
  status: FastingOverrideStatus | null
): FastingPlan {
  const nextOverrides = { ...plan.dateOverrides };
  if (status === null) {
    delete nextOverrides[isoDate];
  } else {
    nextOverrides[isoDate] = status;
  }
  return {
    ...plan,
    dateOverrides: nextOverrides,
    updatedAt: Date.now(),
  };
}

/**
 * Smart 1-tap toggle on a calendar cell:
 * - none -> planned
 * - planned (from weekly) -> skipped (skip just this occurrence)
 * - planned (from override) -> confirmed
 * - confirmed -> cleared (or skipped if weekly)
 * - skipped -> cleared (returns to weekly planned or none)
 */
export function cycleFastingDate(plan: FastingPlan, isoDate: string): FastingPlan {
  const resolved = resolveFastingDay(isoDate, plan);
  const isWeekly = plan.weeklyDays.includes(getIsoWeekday(isoDate));

  if (resolved.status === 'none') {
    return setFastingDateOverride(plan, isoDate, 'planned');
  }
  if (resolved.status === 'planned') {
    return setFastingDateOverride(plan, isoDate, 'confirmed');
  }
  if (resolved.status === 'confirmed') {
    return setFastingDateOverride(plan, isoDate, isWeekly ? 'skipped' : null);
  }
  // skipped -> clear override
  return setFastingDateOverride(plan, isoDate, null);
}

export function applyWatchFastingResponse(
  plan: FastingPlan,
  response: WatchFastingResponse
): FastingPlan {
  return setFastingDateOverride(plan, response.date, response.decision);
}

export function parseWatchFastingResponse(rawJson: string): WatchFastingResponse | null {
  try {
    const parsed = JSON.parse(rawJson) as Partial<WatchFastingResponse>;
    if (!parsed.date || !/^\d{4}-\d{2}-\d{2}$/.test(parsed.date)) return null;
    if (parsed.decision !== 'confirmed' && parsed.decision !== 'skipped') return null;
    return {
      date: parsed.date,
      decision: parsed.decision,
      respondedAt: typeof parsed.respondedAt === 'number' ? parsed.respondedAt : Date.now(),
    };
  } catch {
    return null;
  }
}

export interface CalendarCell {
  isoDate: string | null;
  dayNumber: number | null;
}

/** Builds a Monday-first calendar grid (multiples of 7 cells) for a given year & 1-based month. */
export function buildMonthGrid(year: number, month1To12: number): CalendarCell[] {
  const firstDay = new Date(year, month1To12 - 1, 1);
  const daysInMonth = new Date(year, month1To12, 0).getDate();
  const jsWeekday = firstDay.getDay(); // 0=Sun..6=Sat
  const leadingBlanks = jsWeekday === 0 ? 6 : jsWeekday - 1;

  const cells: CalendarCell[] = [];
  for (let i = 0; i < leadingBlanks; i++) {
    cells.push({ isoDate: null, dayNumber: null });
  }
  for (let d = 1; d <= daysInMonth; d++) {
    const isoDate = `${year}-${String(month1To12).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
    cells.push({ isoDate, dayNumber: d });
  }
  while (cells.length % 7 !== 0) {
    cells.push({ isoDate: null, dayNumber: null });
  }
  return cells;
}

export function findNextFastingDay(
  plan: FastingPlan,
  fromIsoDate: string,
  horizonDays = 60
): { isoDate: string; status: 'planned' | 'confirmed' } | null {
  for (let offset = 0; offset <= horizonDays; offset++) {
    const candidate = addDaysIso(fromIsoDate, offset);
    const { status } = resolveFastingDay(candidate, plan);
    if (status === 'planned' || status === 'confirmed') {
      return { isoDate: candidate, status };
    }
  }
  return null;
}

export function formatFrenchShortDate(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  const dt = new Date(y, m - 1, d);
  const days = ['Dim.', 'Lun.', 'Mar.', 'Mer.', 'Jeu.', 'Ven.', 'Sam.'];
  const months = [
    'janv.',
    'févr.',
    'mars',
    'avr.',
    'mai',
    'juin',
    'juil.',
    'août',
    'sept.',
    'oct.',
    'nov.',
    'déc.',
  ];
  return `${days[dt.getDay()]} ${d} ${months[dt.getMonth()]}`;
}

export function shiftTimeMinutes(hhmm: string, deltaMinutes: number): string {
  const [hRaw, mRaw] = hhmm.split(':').map(Number);
  const hSafe = Number.isFinite(hRaw) ? hRaw : 21;
  const mSafe = Number.isFinite(mRaw) ? mRaw : 0;
  const total = (((hSafe * 60 + mSafe + deltaMinutes) % 1440) + 1440) % 1440;
  const h = Math.floor(total / 60);
  const m = total % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

export async function loadFastingPlan(): Promise<FastingPlan> {
  try {
    const raw = await AsyncStorage.getItem(STORAGE_KEY_FASTING_PLAN);
    if (!raw) return DEFAULT_FASTING_PLAN;
    const parsed = JSON.parse(raw) as Partial<FastingPlan>;
    return {
      weeklyDays: Array.isArray(parsed.weeklyDays) ? parsed.weeklyDays : [],
      dateOverrides:
        parsed.dateOverrides && typeof parsed.dateOverrides === 'object'
          ? parsed.dateOverrides
          : {},
      evePromptTime:
        typeof parsed.evePromptTime === 'string' && /^\d{2}:\d{2}$/.test(parsed.evePromptTime)
          ? parsed.evePromptTime
          : DEFAULT_FASTING_PLAN.evePromptTime,
      suhoorMinutesBeforeFajr:
        typeof parsed.suhoorMinutesBeforeFajr === 'number'
          ? parsed.suhoorMinutesBeforeFajr
          : DEFAULT_FASTING_PLAN.suhoorMinutesBeforeFajr,
      snoozeMinutes:
        typeof parsed.snoozeMinutes === 'number'
          ? parsed.snoozeMinutes
          : DEFAULT_FASTING_PLAN.snoozeMinutes,
      updatedAt: typeof parsed.updatedAt === 'number' ? parsed.updatedAt : 0,
    };
  } catch {
    return DEFAULT_FASTING_PLAN;
  }
}

export async function saveFastingPlan(plan: FastingPlan): Promise<void> {
  await AsyncStorage.setItem(STORAGE_KEY_FASTING_PLAN, JSON.stringify(plan));
}
