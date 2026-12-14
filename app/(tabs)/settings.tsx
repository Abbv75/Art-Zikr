import React, { type ComponentRef, useRef, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Switch, Text, TextInput, View } from 'react-native';
import { BlurTargetView } from 'expo-blur';
import { SafeAreaView } from 'react-native-safe-area-context';
import { SlidersHorizontal } from 'lucide-react-native';
import { AmbientGlassBackdrop } from '@/src/components/AmbientGlassBackdrop';
import { AppHeader } from '@/src/components/AppHeader';
import { LiquidGlassSurface } from '@/src/components/LiquidGlassSurface';
import { usePrayerWatch } from '@/src/context/PrayerWatchContext';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';
import {
  ALADHAN_METHODS,
  AlertablePrayerName,
  PrayerSettings,
  TapSensitivity,
} from '@/src/types/prayer';

const REMINDER_OPTIONS = [0, 5, 10, 15] as const;
const SLEEP_DELAY_OPTIONS = [1, 10, 15, 20, 30] as const;
const ALERTABLE_PRAYERS: AlertablePrayerName[] = ['Fajr', 'Dhuhr', 'Asr', 'Maghrib', 'Isha'];
const SENSITIVITY_OPTIONS: Array<{ value: TapSensitivity; label: string }> = [
  { value: 'low', label: 'Ferme' },
  { value: 'medium', label: 'Normale' },
  { value: 'high', label: 'Légère' },
];

export default function SettingsScreen() {
  const { settings, updateSettings, isSyncing } = usePrayerWatch();
  const backdropRef = useRef<ComponentRef<typeof View> | null>(null);
  const [city, setCity] = useState(settings.city);
  const [country, setCountry] = useState(settings.country);

  const saveLocationMode = (locationMode: PrayerSettings['locationMode']) => {
    updateSettings({ ...settings, locationMode, city, country }, true);
  };

  const toggleSleepPrayer = (prayer: AlertablePrayerName) => {
    const exists = settings.sleepWakePrayers.includes(prayer);
    const next = exists
      ? settings.sleepWakePrayers.filter((p) => p !== prayer)
      : [...settings.sleepWakePrayers, prayer];
    updateSettings({ ...settings, sleepWakePrayers: next }, false);
  };

  return (
    <View style={styles.root}>
      <BlurTargetView ref={backdropRef} style={styles.backdropTarget}>
        <AmbientGlassBackdrop />
      </BlurTargetView>

      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <AppHeader
          title="Réglages"
          subtitle="Horaires, réveil & capteurs"
          subtitleIcon={<SlidersHorizontal color={MobilePalette.textMuted} size={12} strokeWidth={1.8} />}
          blurTargetRef={backdropRef}
        />

        <ScrollView
          style={styles.container}
          contentContainerStyle={styles.content}
          showsVerticalScrollIndicator={false}>
        {/* Sleep Wake-Up Card */}
        <LiquidGlassSurface
          blurTargetRef={backdropRef}
          variant={settings.sleepWakeEnabled ? 'gold' : 'neutral'}
          borderRadius={18}
          intensity={28}
          contentStyle={styles.cardContent}>
          <View style={styles.switchHeader}>
            <View style={{ flex: 1, paddingRight: 12 }}>
              <Text style={styles.cardTitle}>Réveil anti-sommeil (Watch 5)</Text>
              <Text style={styles.helperText}>
                Si tu dors encore après la prière, la montre sonne pour te réveiller
              </Text>
            </View>
            <Switch
              value={settings.sleepWakeEnabled}
              onValueChange={(value) =>
                updateSettings({ ...settings, sleepWakeEnabled: value }, false)
              }
              trackColor={{ false: 'rgba(255, 255, 255, 0.12)', true: MobilePalette.primaryDeep }}
              thumbColor={settings.sleepWakeEnabled ? MobilePalette.primary : MobilePalette.textSecondary}
            />
          </View>

          {settings.sleepWakeEnabled ? (
            <>
              <Text style={styles.subLabel}>Prières surveillées</Text>
              <View style={styles.wrapRow}>
                {ALERTABLE_PRAYERS.map((prayer) => {
                  const active = settings.sleepWakePrayers.includes(prayer);
                  return (
                    <Pressable
                      key={prayer}
                      style={[styles.prayerChip, active && styles.chipActive]}
                      onPress={() => toggleSleepPrayer(prayer)}>
                      <Text style={[styles.chipText, active && styles.chipTextActive]}>
                        {prayer}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>

              <Text style={styles.subLabel}>Délai après l'heure de la prière</Text>
              <View style={styles.row}>
                {SLEEP_DELAY_OPTIONS.map((mins) => {
                  const active = settings.sleepWakeDelayMinutes === mins;
                  return (
                    <Pressable
                      key={mins}
                      style={[styles.chip, active && styles.chipActive]}
                      onPress={() =>
                        updateSettings({ ...settings, sleepWakeDelayMinutes: mins }, false)
                      }>
                      <Text style={[styles.chipText, active && styles.chipTextActive]}>
                        {mins === 1 ? '1m (test)' : `${mins}m`}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            </>
          ) : null}
        </LiquidGlassSurface>

        {/* Location */}
        <View style={styles.sectionBlock}>
          <Text style={styles.sectionTitle}>Localisation</Text>
          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="neutral"
            borderRadius={18}
            intensity={28}
            contentStyle={styles.cardContent}>
            <View style={styles.row}>
              <Pressable
                style={[styles.chip, settings.locationMode === 'gps' && styles.chipActive]}
                onPress={() => saveLocationMode('gps')}>
                <Text
                  style={[styles.chipText, settings.locationMode === 'gps' && styles.chipTextActive]}>
                  GPS automatique
                </Text>
              </Pressable>
              <Pressable
                style={[styles.chip, settings.locationMode === 'city' && styles.chipActive]}
                onPress={() => saveLocationMode('city')}>
                <Text
                  style={[
                    styles.chipText,
                    settings.locationMode === 'city' && styles.chipTextActive,
                  ]}>
                  Ville manuelle
                </Text>
              </Pressable>
            </View>

            {settings.locationMode === 'city' ? (
              <View style={{ gap: 9 }}>
                <TextInput
                  style={styles.input}
                  placeholder="Ville"
                  placeholderTextColor={MobilePalette.textMuted}
                  value={city}
                  onChangeText={setCity}
                />
                <TextInput
                  style={styles.input}
                  placeholder="Pays"
                  placeholderTextColor={MobilePalette.textMuted}
                  value={country}
                  onChangeText={setCountry}
                />
                <Pressable
                  disabled={isSyncing}
                  onPress={() =>
                    updateSettings({ ...settings, locationMode: 'city', city, country }, true)
                  }
                  style={({ pressed }) => [pressed && { opacity: 0.8 }]}>
                  <LiquidGlassSurface
                    blurTargetRef={backdropRef}
                    variant="emerald"
                    borderRadius={12}
                    intensity={24}
                    interactive
                    contentStyle={styles.primaryBtnContent}>
                    <Text style={styles.primaryBtnText}>
                      {isSyncing ? 'Mise à jour...' : 'Mettre à jour & synchroniser'}
                    </Text>
                  </LiquidGlassSurface>
                </Pressable>
              </View>
            ) : null}
          </LiquidGlassSurface>
        </View>

        {/* Aladhan Method */}
        <View style={styles.sectionBlock}>
          <Text style={styles.sectionTitle}>Méthode de calcul Aladhan</Text>
          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="neutral"
            borderRadius={18}
            intensity={28}>
            {ALADHAN_METHODS.map((method, idx) => {
              const active = settings.methodId === method.id;
              const isLast = idx === ALADHAN_METHODS.length - 1;
              return (
                <View key={method.id}>
                  <Pressable
                    style={[styles.optionRow, active && styles.optionRowActive]}
                    onPress={() => updateSettings({ ...settings, methodId: method.id }, true)}>
                    <Text style={[styles.optionText, active && styles.optionTextActive]}>
                      {method.name}
                    </Text>
                    {active ? <View style={styles.optionActiveDot} /> : null}
                  </Pressable>
                  {!isLast ? <View style={styles.insetDivider} /> : null}
                </View>
              );
            })}
          </LiquidGlassSurface>
        </View>

        {/* Reminder Before Prayer */}
        <View style={styles.sectionBlock}>
          <Text style={styles.sectionTitle}>Rappel avant prière (Watch 5)</Text>
          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="neutral"
            borderRadius={18}
            intensity={28}
            contentStyle={styles.cardContent}>
            <View style={styles.row}>
              {REMINDER_OPTIONS.map((mins) => {
                const active = settings.reminderMinutesBefore === mins;
                return (
                  <Pressable
                    key={mins}
                    style={[styles.chip, active && styles.chipActive]}
                    onPress={() =>
                      updateSettings({ ...settings, reminderMinutesBefore: mins }, false)
                    }>
                    <Text style={[styles.chipText, active && styles.chipTextActive]}>
                      {mins === 0 ? 'Aucun' : `${mins} min`}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          </LiquidGlassSurface>
        </View>

        {/* Tap Sensitivity */}
        <View style={styles.sectionBlock}>
          <Text style={styles.sectionTitle}>Sensibilité capteur Tap du doigt</Text>
          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="neutral"
            borderRadius={18}
            intensity={28}
            contentStyle={styles.cardContent}>
            <View style={styles.row}>
              {SENSITIVITY_OPTIONS.map((opt) => {
                const active = settings.tapSensitivity === opt.value;
                return (
                  <Pressable
                    key={opt.value}
                    style={[styles.chip, active && styles.chipActive]}
                    onPress={() =>
                      updateSettings({ ...settings, tapSensitivity: opt.value }, false)
                    }>
                    <Text style={[styles.chipText, active && styles.chipTextActive]}>
                      {opt.label}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          </LiquidGlassSurface>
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
    paddingBottom: 24,
    gap: 18,
  },
  sectionBlock: {
    gap: 10,
  },
  sectionTitle: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
    paddingHorizontal: 2,
  },
  cardContent: {
    padding: 16,
    gap: 11,
  },
  switchHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  cardTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 15,
  },
  helperText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 12,
    marginTop: 3,
  },
  subLabel: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
    marginTop: 2,
  },
  row: {
    flexDirection: 'row',
    gap: 8,
  },
  wrapRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  chip: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 10,
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.06)',
    alignItems: 'center',
  },
  prayerChip: {
    paddingHorizontal: 14,
    paddingVertical: 8,
    borderRadius: 10,
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.06)',
    alignItems: 'center',
  },
  chipActive: {
    backgroundColor: 'rgba(92, 196, 154, 0.15)',
    borderColor: 'rgba(92, 196, 154, 0.36)',
  },
  chipText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  chipTextActive: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyBold,
  },
  input: {
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.08)',
    color: MobilePalette.text,
    borderRadius: 11,
    paddingHorizontal: 13,
    paddingVertical: 11,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 14,
  },
  primaryBtnContent: {
    paddingVertical: 13,
    alignItems: 'center',
  },
  primaryBtnText: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 14,
  },
  optionRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 18,
    paddingVertical: 13,
  },
  optionRowActive: {
    backgroundColor: 'rgba(92, 196, 154, 0.09)',
  },
  optionText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 14,
    flex: 1,
    paddingRight: 10,
  },
  optionTextActive: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
  },
  optionActiveDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
    backgroundColor: MobilePalette.gold,
  },
  insetDivider: {
    height: 1,
    marginHorizontal: 18,
    backgroundColor: 'rgba(255, 255, 255, 0.055)',
  },
});
