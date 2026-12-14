import React, { type ComponentRef, useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { BlurTargetView } from 'expo-blur';
import { router } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { BellRing, ChevronRight, MapPin } from 'lucide-react-native';
import { AmbientGlassBackdrop } from '@/src/components/AmbientGlassBackdrop';
import { AppHeader } from '@/src/components/AppHeader';
import { LiquidGlassSurface } from '@/src/components/LiquidGlassSurface';
import { usePrayerWatch } from '@/src/context/PrayerWatchContext';
import { findNextPrayer } from '@/src/services/aladhanApi';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';
import { PrayerDaySchedule, PrayerName } from '@/src/types/prayer';

const PRAYER_META: Array<{
  key: keyof Pick<PrayerDaySchedule, 'fajr' | 'sunrise' | 'dhuhr' | 'asr' | 'maghrib' | 'isha'>;
  name: PrayerName;
  label: string;
}> = [
  { key: 'fajr', name: 'Fajr', label: 'Fajr' },
  { key: 'sunrise', name: 'Sunrise', label: 'Shuruq' },
  { key: 'dhuhr', name: 'Dhuhr', label: 'Dhuhr' },
  { key: 'asr', name: 'Asr', label: 'Asr' },
  { key: 'maghrib', name: 'Maghrib', label: 'Maghrib' },
  { key: 'isha', name: 'Isha', label: 'Isha' },
];

function formatCountdown(msRemaining: number): string {
  if (msRemaining <= 0) return 'Maintenant';
  const totalMinutes = Math.floor(msRemaining / 60000);
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  return hours > 0 ? `Dans ${hours}h ${String(minutes).padStart(2, '0')}m` : `Dans ${minutes} min`;
}

function formatFrenchDate(isoDate?: string): string {
  const target = isoDate ? new Date(`${isoDate}T12:00:00`) : new Date();
  const formatted = target.toLocaleDateString('fr-FR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  });
  return formatted.charAt(0).toUpperCase() + formatted.slice(1);
}

function computeIntervalProgress(
  schedule: PrayerDaySchedule[],
  nextPrayerTimeMs: number,
  nowMs: number
): { previousLabel: string; progress: number } | null {
  const allPoints: Array<{ label: string; epoch: number }> = [];
  for (const day of schedule.slice(0, 2)) {
    for (const item of PRAYER_META) {
      allPoints.push({ label: `${item.label} ${day.times[item.name]}`, epoch: day[item.key] });
    }
  }
  const nextIndex = allPoints.findIndex((p) => p.epoch === nextPrayerTimeMs);
  if (nextIndex <= 0) return null;
  const prev = allPoints[nextIndex - 1];
  const span = nextPrayerTimeMs - prev.epoch;
  if (span <= 0) return null;
  const ratio = Math.min(1, Math.max(0, (nowMs - prev.epoch) / span));
  return { previousLabel: prev.label, progress: ratio };
}

export default function PrayerScreen() {
  const {
    settings,
    schedule,
    lastSyncAt,
    isLoading,
    isSyncing,
    errorMessage,
    refreshSchedules,
  } = usePrayerWatch();

  const backdropRef = useRef<ComponentRef<typeof View> | null>(null);
  const [nowMs, setNowMs] = useState(Date.now());

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 15000);
    return () => clearInterval(timer);
  }, []);

  const todayIso = new Date(nowMs).toISOString().slice(0, 10);
  const todaySchedule = schedule.find((d) => d.date === todayIso) ?? schedule[0];
  const nextPrayer = useMemo(() => findNextPrayer(schedule, nowMs), [schedule, nowMs]);
  const intervalInfo = useMemo(
    () => (nextPrayer ? computeIntervalProgress(schedule, nextPrayer.timeMs, nowMs) : null),
    [schedule, nextPrayer, nowMs]
  );

  const locationText =
    settings.locationMode === 'gps' ? 'Position GPS' : `${settings.city}, ${settings.country}`;

  return (
    <View style={styles.root}>
      <BlurTargetView ref={backdropRef} style={styles.backdropTarget}>
        <AmbientGlassBackdrop />
      </BlurTargetView>

      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <AppHeader
          title={formatFrenchDate(todaySchedule?.date)}
          subtitle={locationText}
          subtitleIcon={<MapPin color={MobilePalette.textMuted} size={12} strokeWidth={1.8} />}
          blurTargetRef={backdropRef}
        />

        <ScrollView
          style={styles.container}
          contentContainerStyle={styles.content}
          showsVerticalScrollIndicator={false}
          refreshControl={
            <RefreshControl
              refreshing={isSyncing}
              onRefresh={() => refreshSchedules(settings, true)}
              tintColor={MobilePalette.primary}
            />
          }>

          {errorMessage ? (
            <LiquidGlassSurface
              blurTargetRef={backdropRef}
              variant="danger"
              borderRadius={14}
              intensity={24}
              contentStyle={styles.errorBoxContent}>
              <Text style={styles.errorText}>{errorMessage}</Text>
            </LiquidGlassSurface>
          ) : null}

          {/* Refined Obsidian Glass Hero Card */}
          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="gold"
            borderRadius={22}
            intensity={28}
            contentStyle={styles.heroSection}>
            {isLoading ? (
              <ActivityIndicator color={MobilePalette.primary} style={{ marginVertical: 40 }} />
            ) : nextPrayer ? (
              <>
                <Text style={styles.heroOverline}>Prochaine prière</Text>
                <Text style={styles.heroPrayerName}>
                  {PRAYER_META.find((p) => p.name === nextPrayer.name)?.label ?? nextPrayer.name}
                </Text>
                <Text style={styles.heroTime}>{nextPrayer.timeLabel}</Text>
                <Text style={styles.countdownText}>
                  {formatCountdown(nextPrayer.timeMs - nowMs)}
                </Text>

                {intervalInfo ? (
                  <View style={styles.timelineWrap}>
                    <View style={styles.timelineTrack}>
                      <View
                        style={[
                          styles.timelineFill,
                          { width: `${Math.round(intervalInfo.progress * 100)}%` },
                        ]}
                      />
                    </View>
                    <View style={styles.timelineLabels}>
                      <Text style={styles.timelineMeta}>{intervalInfo.previousLabel}</Text>
                      <Text style={styles.timelineMeta}>
                        {nextPrayer.name} {nextPrayer.timeLabel}
                      </Text>
                    </View>
                  </View>
                ) : null}
              </>
            ) : (
              <View style={styles.emptyWrap}>
                <Text style={styles.emptyTitle}>Horaires indisponibles</Text>
                <Text style={styles.emptySubtitle}>
                  Tirez vers le bas pour charger les horaires Aladhan
                </Text>
              </View>
            )}
          </LiquidGlassSurface>

          {/* Architectural Frosted Glass Timetable */}
          {todaySchedule ? (
            <View style={styles.scheduleSection}>
              <View style={styles.sectionHeader}>
                <Text style={styles.sectionTitle}>Horaires du jour</Text>
                {lastSyncAt ? (
                  <Text style={styles.syncTimestamp}>
                    Synchro{' '}
                    {new Date(lastSyncAt).toLocaleTimeString('fr-FR', {
                      hour: '2-digit',
                      minute: '2-digit',
                    })}
                  </Text>
                ) : null}
              </View>

              <LiquidGlassSurface
                blurTargetRef={backdropRef}
                variant="neutral"
                borderRadius={18}
                intensity={28}>
                {PRAYER_META.map((item, idx) => {
                  const epoch = todaySchedule[item.key];
                  const isNext =
                    nextPrayer?.name === item.name && nextPrayer?.date === todaySchedule.date;
                  const isPast = !isNext && epoch < nowMs;
                  const isLast = idx === PRAYER_META.length - 1;

                  return (
                    <View key={item.name}>
                      <View style={[styles.prayerRow, isNext && styles.prayerRowActive]}>
                        <View style={styles.prayerLeft}>
                          <View
                            style={[
                              styles.rowIndicator,
                              isNext
                                ? styles.indicatorActive
                                : isPast
                                  ? styles.indicatorPast
                                  : styles.indicatorUpcoming,
                            ]}
                          />
                          <Text
                            style={[
                              styles.prayerName,
                              isNext && styles.prayerNameActive,
                              isPast && styles.prayerTextPast,
                            ]}>
                            {item.label}
                          </Text>
                        </View>

                        <Text
                          style={[
                            styles.prayerTime,
                            isNext && styles.prayerTimeActive,
                            isPast && styles.prayerTextPast,
                          ]}>
                          {todaySchedule.times[item.name]}
                        </Text>
                      </View>
                      {!isLast ? <View style={styles.insetDivider} /> : null}
                    </View>
                  );
                })}
              </LiquidGlassSurface>
            </View>
          ) : null}

          {/* Discreet Smoked Glass Wake Shortcut */}
          <Pressable
            onPress={() => router.push('/(tabs)/settings')}
            style={({ pressed }) => [pressed && { opacity: 0.78 }]}>
            <LiquidGlassSurface
              blurTargetRef={backdropRef}
              variant="neutral"
              borderRadius={14}
              intensity={24}
              interactive
              contentStyle={styles.wakeStripContent}>
              <View style={styles.wakeLeft}>
                <BellRing
                  color={settings.sleepWakeEnabled ? MobilePalette.gold : MobilePalette.textMuted}
                  size={15}
                  strokeWidth={1.8}
                />
                <Text style={styles.wakeText}>
                  {settings.sleepWakeEnabled && settings.sleepWakePrayers.length > 0
                    ? `Réveil montre : ${settings.sleepWakePrayers.join(', ')} (+${settings.sleepWakeDelayMinutes} min)`
                    : 'Réveil anti-sommeil montre désactivé'}
                </Text>
              </View>
              <ChevronRight color={MobilePalette.textMuted} size={16} strokeWidth={1.8} />
            </LiquidGlassSurface>
          </Pressable>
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
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
  },
  safeArea: {
    flex: 1,
    backgroundColor: 'transparent',
  },
  container: {
    flex: 1,
    backgroundColor: 'transparent',
  },
  content: {
    paddingHorizontal: 20,
    paddingTop: 14,
    paddingBottom: 16,
    gap: 15,
  },
  errorBoxContent: {
    padding: 12,
  },
  errorText: {
    color: MobilePalette.dangerText,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 13,
  },
  heroSection: {
    alignItems: 'center',
    paddingTop: 18,
    paddingBottom: 16,
    paddingHorizontal: 20,
  },
  heroOverline: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
    marginBottom: 2,
  },
  heroPrayerName: {
    color: MobilePalette.primary,
    fontFamily: MobileFonts.displaySemiBold,
    fontSize: 22,
    letterSpacing: -0.2,
  },
  heroTime: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 56,
    lineHeight: 62,
    letterSpacing: -1.8,
    fontVariant: ['tabular-nums'],
    marginTop: 2,
  },
  countdownText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13.5,
    marginTop: 4,
  },
  timelineWrap: {
    width: '100%',
    marginTop: 18,
    gap: 7,
  },
  timelineTrack: {
    height: 2.5,
    width: '100%',
    backgroundColor: 'rgba(255, 255, 255, 0.08)',
    borderRadius: 999,
    overflow: 'hidden',
  },
  timelineFill: {
    height: '100%',
    backgroundColor: MobilePalette.primary,
    borderRadius: 999,
  },
  timelineLabels: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  timelineMeta: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11.5,
    fontVariant: ['tabular-nums'],
  },
  emptyWrap: {
    alignItems: 'center',
    paddingVertical: 20,
    gap: 6,
  },
  emptyTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 16,
  },
  emptySubtitle: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 13,
    textAlign: 'center',
  },
  scheduleSection: {
    gap: 10,
  },
  sectionHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'baseline',
    paddingHorizontal: 2,
  },
  sectionTitle: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
  syncTimestamp: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11.5,
    fontVariant: ['tabular-nums'],
  },
  prayerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingVertical: 12.5,
    paddingHorizontal: 18,
  },
  prayerRowActive: {
    backgroundColor: 'rgba(92, 196, 154, 0.09)',
  },
  insetDivider: {
    height: 1,
    marginHorizontal: 18,
    backgroundColor: 'rgba(255, 255, 255, 0.055)',
  },
  prayerLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  rowIndicator: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  indicatorActive: {
    backgroundColor: MobilePalette.gold,
  },
  indicatorPast: {
    backgroundColor: 'rgba(255, 255, 255, 0.16)',
  },
  indicatorUpcoming: {
    backgroundColor: MobilePalette.primary,
  },
  prayerName: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 15,
  },
  prayerNameActive: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
  },
  prayerTime: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 16,
    fontVariant: ['tabular-nums'],
  },
  prayerTimeActive: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyBold,
  },
  prayerTextPast: {
    color: MobilePalette.textMuted,
  },
  wakeStripContent: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 16,
    paddingVertical: 13,
  },
  wakeLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    flex: 1,
    paddingRight: 8,
  },
  wakeText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12.5,
  },
});
