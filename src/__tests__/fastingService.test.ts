import { DEFAULT_FASTING_PLAN } from '../types/fasting';
import {
  applySunnahRoutine,
  applyWatchFastingResponse,
  buildMonthGrid,
  cycleFastingDate,
  findNextFastingDay,
  getIsoWeekday,
  resolveFastingDay,
  setFastingDateOverride,
  shiftTimeMinutes,
  toggleWeeklyDay,
} from '../services/fastingService';

describe('fastingService calendar & routine logic', () => {
  it('resolves weekly routines and lets per-date overrides win', () => {
    // 2026-12-14 is Monday (1), 2026-12-17 is Thursday (4)
    expect(getIsoWeekday('2026-12-14')).toBe(1);
    expect(getIsoWeekday('2026-12-17')).toBe(4);

    let plan = applySunnahRoutine(DEFAULT_FASTING_PLAN);
    expect(plan.weeklyDays).toEqual([1, 4]);
    expect(resolveFastingDay('2026-12-14', plan)).toEqual({ status: 'planned', source: 'weekly' });
    expect(resolveFastingDay('2026-12-15', plan)).toEqual({ status: 'none', source: 'none' });

    // Skip one Thursday without removing the routine
    plan = setFastingDateOverride(plan, '2026-12-17', 'skipped');
    expect(resolveFastingDay('2026-12-17', plan)).toEqual({ status: 'skipped', source: 'override' });
    expect(resolveFastingDay('2026-12-24', plan)).toEqual({ status: 'planned', source: 'weekly' });
  });

  it('applies watch fasting decision cleanly', () => {
    const plan = applyWatchFastingResponse(DEFAULT_FASTING_PLAN, {
      date: '2026-12-16',
      decision: 'confirmed',
      respondedAt: 123456,
    });
    expect(resolveFastingDay('2026-12-16', plan)).toEqual({
      status: 'confirmed',
      source: 'override',
    });
  });

  it('cycles a single date cleanly', () => {
    let plan = DEFAULT_FASTING_PLAN;
    plan = cycleFastingDate(plan, '2026-12-16');
    expect(resolveFastingDay('2026-12-16', plan).status).toBe('planned');
    plan = cycleFastingDate(plan, '2026-12-16');
    expect(resolveFastingDay('2026-12-16', plan).status).toBe('confirmed');
    plan = cycleFastingDate(plan, '2026-12-16');
    expect(resolveFastingDay('2026-12-16', plan).status).toBe('none');
  });

  it('finds the next planned or confirmed fasting day skipping skipped dates', () => {
    let plan = toggleWeeklyDay(DEFAULT_FASTING_PLAN, 4); // Thursdays
    plan = setFastingDateOverride(plan, '2026-12-17', 'skipped');
    const next = findNextFastingDay(plan, '2026-12-15');
    expect(next).toEqual({ isoDate: '2026-12-24', status: 'planned' });
  });

  it('builds valid Monday-first calendar grids and shifts times safely', () => {
    const grid = buildMonthGrid(2026, 12); // Dec 2026 starts on Tuesday -> 1 leading blank
    expect(grid.length % 7).toBe(0);
    expect(grid[0].isoDate).toBeNull();
    expect(grid[1].isoDate).toBe('2026-12-01');
    expect(grid.filter((c) => c.isoDate !== null)).toHaveLength(31);

    expect(shiftTimeMinutes('21:00', 15)).toBe('21:15');
    expect(shiftTimeMinutes('00:00', -15)).toBe('23:45');
  });
});
