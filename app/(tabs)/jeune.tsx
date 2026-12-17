import React, { type ComponentRef, useMemo, useRef, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { BlurTargetView } from 'expo-blur';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  Bell,
  Check,
  ChevronLeft,
  ChevronRight,
  Minus,
  MoonStar,
  Plus,
  Sparkles,
  Watch,
  X,
} from 'lucide-react-native';
import { AmbientGlassBackdrop } from '@/src/components/AmbientGlassBackdrop';
import { AppHeader } from '@/src/components/AppHeader';
import { LiquidGlassSurface } from '@/src/components/LiquidGlassSurface';
import { usePrayerWatch } from '@/src/context/PrayerWatchContext';
import { useFastingPlan } from '@/src/hooks/useFastingPlan';
import {
  buildMonthGrid,
  findNextFastingDay,
  formatFrenchShortDate,
  getIsoWeekday,
  resolveFastingDay,
  toIsoDateLocal,
} from '@/src/services/fastingService';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';
import { WEEKDAY_LABELS } from '@/src/types/fasting';

const MONTH_NAMES_FR = [
  'Janvier',
  'Février',
  'Mars',
  'Avril',
  'Mai',
  'Juin',
  'Juillet',
  'Août',
  'Septembre',
  'Octobre',
  'Novembre',
  'Décembre',
];

const SUHOOR_PRESETS = [0, 15, 30, 45, 60] as const;

export default function JeuneScreen() {
  const backdropRef = useRef<ComponentRef<typeof View> | null>(null);
  const { schedule } = usePrayerWatch();
  const {
    plan,
    syncNotice,
    clearSyncNotice,
    setDateStatus,
    toggleWeekly,
    toggleSunnah,
    shiftEveTime,
    setSuhoorMinutes,
    testWatchPrompt,
  } = useFastingPlan();

  const today = useMemo(() => new Date(), []);
  const todayIso = useMemo(() => toIsoDateLocal(today), [today]);

  const [viewYear, setViewYear] = useState(today.getFullYear());
  const [viewMonth, setViewMonth] = useState(today.getMonth() + 1); // 1..12
  const [selectedIso, setSelectedIso] = useState<string>(todayIso);

  const monthCells = useMemo(() => buildMonthGrid(viewYear, viewMonth), [viewYear, viewMonth]);

  const scheduleByDate = useMemo(() => {
    const map = new Map<string, { fajr: string; maghrib: string }>();
    for (const day of schedule) {
      map.set(day.date, { fajr: day.times.Fajr, maghrib: day.times.Maghrib });
    }
    return map;
  }, [schedule]);

  const nextFasting = useMemo(() => findNextFastingDay(plan, todayIso), [plan, todayIso]);

  const monthStats = useMemo(() => {
    let confirmed = 0;
    let planned = 0;
    for (const cell of monthCells) {
      if (!cell.isoDate) continue;
      const res = resolveFastingDay(cell.isoDate, plan);
      if (res.status === 'confirmed') confirmed += 1;
      else if (res.status === 'planned') planned += 1;
    }
    return { confirmed, planned };
  }, [monthCells, plan]);

  const selectedResolved = resolveFastingDay(selectedIso, plan);
  const selectedIsWeekly = plan.weeklyDays.includes(getIsoWeekday(selectedIso));
  const selectedTimes = scheduleByDate.get(selectedIso);
  const nextTimes = nextFasting ? scheduleByDate.get(nextFasting.isoDate) : undefined;
  const isSunnahActive =
    plan.weeklyDays.length === 2 && plan.weeklyDays.includes(1) && plan.weeklyDays.includes(4);

  const goPrevMonth = () => {
    if (viewMonth === 1) {
      setViewMonth(12);
      setViewYear((y) => y - 1);
    } else {
      setViewMonth((m) => m - 1);
    }
  };

  const goNextMonth = () => {
    if (viewMonth === 12) {
      setViewMonth(1);
      setViewYear((y) => y + 1);
    } else {
      setViewMonth((m) => m + 1);
    }
  };

  return (
    <View style={styles.root}>
      <BlurTargetView ref={backdropRef} style={styles.backdropTarget}>
        <AmbientGlassBackdrop />
      </BlurTargetView>

      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <AppHeader
          title="Calendrier Jeûne"
          subtitle="Planifiez ici · rappels Fajr & Maghrib sur la montre"
          blurTargetRef={backdropRef}
        />

        <ScrollView
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}>
          {/* Sync Toast */}
          {syncNotice && (
            <Pressable onPress={clearSyncNotice} style={styles.toast}>
              <Text style={styles.toastText}>{syncNotice}</Text>
              <X color={MobilePalette.primarySoft} size={14} />
            </Pressable>
          )}

          {/* Hero Summary */}
          <LiquidGlassSurface blurTargetRef={backdropRef} style={styles.heroCard}>
            <View style={styles.heroTop}>
              <View style={styles.heroIconBox}>
                <MoonStar color={MobilePalette.gold} size={18} />
              </View>
              <View style={styles.heroMeta}>
                <Text style={styles.heroLabel}>Prochain jour de jeûne</Text>
                <Text style={styles.heroValue}>
                  {nextFasting
                    ? `${formatFrenchShortDate(nextFasting.isoDate)} · ${
                        nextFasting.status === 'confirmed' ? 'Confirmé ✓' : 'Planifié'
                      }`
                    : 'Aucun jour planifié'}
                </Text>
                {nextTimes && (
                  <Text style={styles.heroSub}>
                    Début Fajr {nextTimes.fajr}  ·  Rupture Maghrib {nextTimes.maghrib}
                  </Text>
                )}
              </View>
            </View>

            <View style={styles.heroStatsRow}>
              <View style={styles.statPill}>
                <Text style={styles.statNum}>{monthStats.confirmed}</Text>
                <Text style={styles.statCaption}>confirmé(s)</Text>
              </View>
              <View style={styles.statPill}>
                <Text style={[styles.statNum, { color: MobilePalette.gold }]}>
                  {monthStats.planned}
                </Text>
                <Text style={styles.statCaption}>planifié(s) ce mois</Text>
              </View>
            </View>
          </LiquidGlassSurface>

          {/* Monthly Interactive Calendar */}
          <View style={styles.card}>
            <View style={styles.monthHeader}>
              <Pressable onPress={goPrevMonth} style={styles.navBtn} hitSlop={8}>
                <ChevronLeft color={MobilePalette.text} size={18} />
              </Pressable>
              <Text style={styles.monthTitle}>
                {MONTH_NAMES_FR[viewMonth - 1]} {viewYear}
              </Text>
              <Pressable onPress={goNextMonth} style={styles.navBtn} hitSlop={8}>
                <ChevronRight color={MobilePalette.text} size={18} />
              </Pressable>
            </View>

            {/* Weekday Headers */}
            <View style={styles.weekHeaderRow}>
              {WEEKDAY_LABELS.map((w) => (
                <Text key={w.day} style={styles.weekHeaderText}>
                  {w.short}
                </Text>
              ))}
            </View>

            {/* Day Grid */}
            <View style={styles.calendarGrid}>
              {monthCells.map((cell, idx) => {
                if (!cell.isoDate || cell.dayNumber === null) {
                  return <View key={`empty_${idx}`} style={styles.dayCellWrap} />;
                }
                const iso = cell.isoDate;
                const resolved = resolveFastingDay(iso, plan);
                const isSelected = iso === selectedIso;
                const isToday = iso === todayIso;

                return (
                  <Pressable
                    key={iso}
                    onPress={() => setSelectedIso(iso)}
                    style={styles.dayCellWrap}>
                    <View
                      style={[
                        styles.dayCell,
                        resolved.status === 'confirmed' && styles.dayConfirmed,
                        resolved.status === 'planned' && styles.dayPlanned,
                        resolved.status === 'skipped' && styles.daySkipped,
                        isToday && styles.dayToday,
                        isSelected && styles.daySelected,
                      ]}>
                      <Text
                        style={[
                          styles.dayText,
                          resolved.status === 'confirmed' && styles.dayTextConfirmed,
                          resolved.status === 'planned' && styles.dayTextPlanned,
                          resolved.status === 'skipped' && styles.dayTextSkipped,
                        ]}>
                        {cell.dayNumber}
                      </Text>
                    </View>
                  </Pressable>
                );
              })}
            </View>

            {/* Legend */}
            <View style={styles.legendRow}>
              <View style={styles.legendItem}>
                <View style={[styles.legendDot, { backgroundColor: MobilePalette.primary }]} />
                <Text style={styles.legendText}>Confirmé</Text>
              </View>
              <View style={styles.legendItem}>
                <View style={[styles.legendDot, { backgroundColor: MobilePalette.gold }]} />
                <Text style={styles.legendText}>Planifié</Text>
              </View>
              <View style={styles.legendItem}>
                <View style={[styles.legendDot, { backgroundColor: MobilePalette.textMuted }]} />
                <Text style={styles.legendText}>Non jeûné</Text>
              </View>
            </View>

            {/* Selected Day Action Bar */}
            <View style={styles.selectedPanel}>
              <View style={styles.selectedHeader}>
                <View>
                  <Text style={styles.selectedDateTitle}>
                    {formatFrenchShortDate(selectedIso)}
                    {selectedIso === todayIso ? ' (Aujourd’hui)' : ''}
                  </Text>
                  <Text style={styles.selectedDateSub}>
                    {selectedTimes
                      ? `Fajr ${selectedTimes.fajr} · Maghrib ${selectedTimes.maghrib}`
                      : 'Horaires synchronisés sur 30 jours glissants'}
                  </Text>
                </View>
                <Text style={styles.selectedStatusTag}>
                  {selectedResolved.status === 'confirmed'
                    ? 'Confirmé ✓'
                    : selectedResolved.status === 'planned'
                      ? selectedResolved.source === 'weekly'
                        ? 'Routine'
                        : 'Planifié'
                      : selectedResolved.status === 'skipped'
                        ? 'Sauté'
                        : 'Libre'}
                </Text>
              </View>

              <View style={styles.selectedActionsRow}>
                <Pressable
                  onPress={() => setDateStatus(selectedIso, 'planned')}
                  style={[
                    styles.dayActionBtn,
                    selectedResolved.status === 'planned' && styles.dayActionGold,
                  ]}>
                  <Text
                    style={[
                      styles.dayActionText,
                      selectedResolved.status === 'planned' && styles.dayActionTextDark,
                    ]}>
                    Planifier
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() => setDateStatus(selectedIso, 'confirmed')}
                  style={[
                    styles.dayActionBtn,
                    selectedResolved.status === 'confirmed' && styles.dayActionGreen,
                  ]}>
                  <Check
                    color={
                      selectedResolved.status === 'confirmed'
                        ? MobilePalette.bg
                        : MobilePalette.primary
                    }
                    size={13}
                  />
                  <Text
                    style={[
                      styles.dayActionText,
                      selectedResolved.status === 'confirmed' && styles.dayActionTextDark,
                    ]}>
                    Je jeûne
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() =>
                    setDateStatus(selectedIso, selectedIsWeekly ? 'skipped' : null)
                  }
                  style={[
                    styles.dayActionBtn,
                    selectedResolved.status === 'skipped' && styles.dayActionDanger,
                  ]}>
                  <Text
                    style={[
                      styles.dayActionText,
                      selectedResolved.status === 'skipped' && { color: MobilePalette.dangerText },
                    ]}>
                    {selectedIsWeekly ? 'Sauter' : 'Effacer'}
                  </Text>
                </Pressable>
              </View>
            </View>
          </View>

          {/* Weekly Routine Card */}
          <View style={styles.card}>
            <View style={styles.sectionHeader}>
              <Text style={styles.sectionTitle}>Routines hebdomadaires</Text>
              <Pressable
                onPress={toggleSunnah}
                style={[styles.sunnahBtn, isSunnahActive && styles.sunnahBtnActive]}>
                <Sparkles
                  color={isSunnahActive ? MobilePalette.bg : MobilePalette.gold}
                  size={13}
                />
                <Text style={[styles.sunnahText, isSunnahActive && styles.sunnahTextActive]}>
                  Sunnah (Lun & Jeu)
                </Text>
              </Pressable>
            </View>

            <Text style={styles.sectionHint}>
              Les jours sélectionnés sont automatiquement planifiés chaque semaine.
            </Text>

            <View style={styles.weekdayRow}>
              {WEEKDAY_LABELS.map((w) => {
                const active = plan.weeklyDays.includes(w.day);
                return (
                  <Pressable
                    key={w.day}
                    onPress={() => toggleWeekly(w.day)}
                    style={[styles.weekdayPill, active && styles.weekdayPillActive]}>
                    <Text style={[styles.weekdayText, active && styles.weekdayTextActive]}>
                      {w.short}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          </View>

          {/* Watch Notifications Settings */}
          <View style={styles.card}>
            <View style={styles.sectionHeader}>
              <View style={styles.iconTitleRow}>
                <Bell color={MobilePalette.primary} size={16} />
                <Text style={styles.sectionTitle}>Notifications sur la montre</Text>
              </View>
            </View>

            <Text style={styles.sectionHint}>
              La veille au soir d’un jour planifié, la montre vous demande : « Je jeûne », « Pas
              demain » ou « Plus tard » (+30 min). Si confirmé, rappels Suhoor, Fajr (début) et
              Maghrib (rupture).
            </Text>

            {/* Eve prompt time stepper */}
            <View style={styles.settingRow}>
              <View style={styles.settingLabelCol}>
                <Text style={styles.settingTitle}>Question la veille</Text>
                <Text style={styles.settingSub}>Envoi sur la montre</Text>
              </View>
              <View style={styles.stepperControls}>
                <Pressable onPress={() => shiftEveTime(-15)} style={styles.stepperBtn}>
                  <Minus color={MobilePalette.text} size={14} />
                </Pressable>
                <Text style={styles.timeValue}>{plan.evePromptTime}</Text>
                <Pressable onPress={() => shiftEveTime(15)} style={styles.stepperBtn}>
                  <Plus color={MobilePalette.text} size={14} />
                </Pressable>
              </View>
            </View>

            {/* Suhoor minutes before Fajr */}
            <Text style={[styles.settingTitle, { marginTop: 6 }]}>Rappel Suhoor avant Fajr</Text>
            <View style={styles.chipRow}>
              {SUHOOR_PRESETS.map((mins) => {
                const selected = plan.suhoorMinutesBeforeFajr === mins;
                return (
                  <Pressable
                    key={mins}
                    onPress={() => setSuhoorMinutes(mins)}
                    style={[styles.presetChip, selected && styles.presetChipActive]}>
                    <Text style={[styles.presetChipText, selected && styles.presetChipTextActive]}>
                      {mins === 0 ? 'Désactivé' : `${mins} min`}
                    </Text>
                  </Pressable>
                );
              })}
            </View>

            {/* Test notification button */}
            <Pressable onPress={testWatchPrompt} style={styles.testWatchBtn}>
              <Watch color={MobilePalette.gold} size={16} />
              <Text style={styles.testWatchText}>Tester la notification sur la montre</Text>
            </Pressable>
          </View>
        </ScrollView>
      </SafeAreaView>
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: MobilePalette.bg,
  },
  backdropTarget: {
    ...StyleSheet.absoluteFill,
  },
  safeArea: {
    flex: 1,
  },
  scrollContent: {
    paddingHorizontal: 18,
    paddingBottom: 28,
    gap: 14,
  },
  toast: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
    paddingHorizontal: 12,
    paddingVertical: 9,
    borderRadius: 12,
    backgroundColor: MobilePalette.surfaceActive,
    borderWidth: 1,
    borderColor: MobilePalette.borderActive,
  },
  toastText: {
    flex: 1,
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  heroCard: {
    borderRadius: 20,
    padding: 15,
    gap: 12,
  },
  heroTop: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  heroIconBox: {
    width: 40,
    height: 40,
    borderRadius: 14,
    backgroundColor: MobilePalette.goldDeep,
    borderWidth: 1,
    borderColor: 'rgba(223, 197, 142, 0.35)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  heroMeta: {
    flex: 1,
  },
  heroLabel: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 11,
  },
  heroValue: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.displaySemiBold,
    fontSize: 16,
    marginTop: 1,
  },
  heroSub: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 11,
    marginTop: 2,
  },
  heroStatsRow: {
    flexDirection: 'row',
    gap: 10,
  },
  statPill: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 8,
    borderRadius: 12,
    backgroundColor: 'rgba(17, 21, 20, 0.72)',
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  statNum: {
    color: MobilePalette.primary,
    fontFamily: MobileFonts.displayBold,
    fontSize: 18,
  },
  statCaption: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
  },
  card: {
    backgroundColor: MobilePalette.surface,
    borderRadius: 20,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    padding: 14,
    gap: 10,
  },
  monthHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  navBtn: {
    width: 34,
    height: 34,
    borderRadius: 17,
    backgroundColor: MobilePalette.surfaceRaised,
    alignItems: 'center',
    justifyContent: 'center',
  },
  monthTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.displaySemiBold,
    fontSize: 16,
  },
  weekHeaderRow: {
    flexDirection: 'row',
    marginTop: 4,
  },
  weekHeaderText: {
    flex: 1,
    textAlign: 'center',
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11,
  },
  calendarGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
  },
  dayCellWrap: {
    width: '14.2857%',
    aspectRatio: 1,
    padding: 3,
    alignItems: 'center',
    justifyContent: 'center',
  },
  dayCell: {
    width: '100%',
    height: '100%',
    borderRadius: 11,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'transparent',
  },
  dayConfirmed: {
    backgroundColor: MobilePalette.primary,
  },
  dayPlanned: {
    backgroundColor: MobilePalette.goldDeep,
    borderWidth: 1,
    borderColor: 'rgba(223, 197, 142, 0.5)',
  },
  daySkipped: {
    backgroundColor: MobilePalette.surfaceRaised,
    opacity: 0.55,
  },
  dayToday: {
    borderWidth: 1.5,
    borderColor: MobilePalette.text,
  },
  daySelected: {
    borderWidth: 2,
    borderColor: MobilePalette.primarySoft,
  },
  dayText: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
  dayTextConfirmed: {
    color: MobilePalette.bg,
    fontFamily: MobileFonts.bodyBold,
  },
  dayTextPlanned: {
    color: MobilePalette.gold,
  },
  dayTextSkipped: {
    color: MobilePalette.textMuted,
    textDecorationLine: 'line-through',
  },
  legendRow: {
    flexDirection: 'row',
    justifyContent: 'center',
    gap: 16,
    paddingTop: 2,
  },
  legendItem: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  legendDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  legendText: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
  },
  selectedPanel: {
    marginTop: 4,
    paddingTop: 12,
    borderTopWidth: 1,
    borderTopColor: MobilePalette.border,
    gap: 10,
  },
  selectedHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  selectedDateTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 14,
  },
  selectedDateSub: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
    marginTop: 2,
  },
  selectedStatusTag: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  selectedActionsRow: {
    flexDirection: 'row',
    gap: 8,
  },
  dayActionBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 5,
    paddingVertical: 9,
    borderRadius: 12,
    backgroundColor: MobilePalette.surfaceRaised,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  dayActionGold: {
    backgroundColor: MobilePalette.gold,
    borderColor: MobilePalette.gold,
  },
  dayActionGreen: {
    backgroundColor: MobilePalette.primary,
    borderColor: MobilePalette.primary,
  },
  dayActionDanger: {
    backgroundColor: MobilePalette.dangerBg,
    borderColor: MobilePalette.dangerBorder,
  },
  dayActionText: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  dayActionTextDark: {
    color: MobilePalette.bg,
  },
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  iconTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  sectionTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 14,
  },
  sectionHint: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 12,
    lineHeight: 17,
  },
  sunnahBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 14,
    backgroundColor: MobilePalette.goldDeep,
    borderWidth: 1,
    borderColor: 'rgba(223, 197, 142, 0.35)',
  },
  sunnahBtnActive: {
    backgroundColor: MobilePalette.gold,
    borderColor: MobilePalette.gold,
  },
  sunnahText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11,
  },
  sunnahTextActive: {
    color: MobilePalette.bg,
  },
  weekdayRow: {
    flexDirection: 'row',
    gap: 6,
  },
  weekdayPill: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 12,
    backgroundColor: MobilePalette.surfaceRaised,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    alignItems: 'center',
  },
  weekdayPillActive: {
    backgroundColor: MobilePalette.surfaceActive,
    borderColor: MobilePalette.primary,
  },
  weekdayText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11,
  },
  weekdayTextActive: {
    color: MobilePalette.primarySoft,
  },
  settingRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    backgroundColor: MobilePalette.surfaceRaised,
    borderRadius: 14,
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  settingLabelCol: {
    flex: 1,
  },
  settingTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
  settingSub: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
    marginTop: 1,
  },
  stepperControls: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  stepperBtn: {
    width: 30,
    height: 30,
    borderRadius: 15,
    backgroundColor: MobilePalette.bg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  timeValue: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.displayBold,
    fontSize: 16,
    minWidth: 50,
    textAlign: 'center',
  },
  chipRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  presetChip: {
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 14,
    backgroundColor: MobilePalette.surfaceRaised,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  presetChipActive: {
    backgroundColor: MobilePalette.primary,
    borderColor: MobilePalette.primary,
  },
  presetChipText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  presetChipTextActive: {
    color: MobilePalette.bg,
  },
  testWatchBtn: {
    marginTop: 6,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 11,
    borderRadius: 14,
    backgroundColor: MobilePalette.goldDeep,
    borderWidth: 1,
    borderColor: 'rgba(223, 197, 142, 0.4)',
  },
  testWatchText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
});
