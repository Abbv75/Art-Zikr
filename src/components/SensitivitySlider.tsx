import React, { useEffect, useRef, useState } from 'react';
import { PanResponder, Pressable, StyleSheet, Text, View } from 'react-native';
import { Minus, Plus } from 'lucide-react-native';

import { MobileFonts, MobilePalette } from '@/src/theme/tokens';
import { normalizeTapSensitivity } from '@/src/types/prayer';

interface SensitivitySliderProps {
  value: number;
  onCommit: (level: number) => void;
}

function describeSensitivity(level: number): string {
  if (level < 35) return 'Ferme';
  if (level < 75) return 'Équilibrée';
  return 'Légère';
}

/**
 * Custom obsidian/sage horizontal slider (1%..100%) for watch finger-tap sensitivity.
 */
export function SensitivitySlider({ value, onCommit }: SensitivitySliderProps) {
  const normalized = normalizeTapSensitivity(value);
  const [draft, setDraft] = useState(normalized);
  const trackWidthRef = useRef(1);
  const latestDraftRef = useRef(normalized);

  useEffect(() => {
    setDraft(normalized);
    latestDraftRef.current = normalized;
  }, [normalized]);

  const computeLevelFromX = (x: number): number => {
    const width = Math.max(1, trackWidthRef.current);
    const ratio = Math.min(1, Math.max(0, x / width));
    return Math.min(100, Math.max(1, Math.round(1 + ratio * 99)));
  };

  const panResponder = useRef(
    PanResponder.create({
      onStartShouldSetPanResponder: () => true,
      onMoveShouldSetPanResponder: () => true,
      onPanResponderTerminationRequest: () => false,
      onPanResponderGrant: (evt) => {
        const next = computeLevelFromX(evt.nativeEvent.locationX);
        latestDraftRef.current = next;
        setDraft(next);
      },
      onPanResponderMove: (evt) => {
        const next = computeLevelFromX(evt.nativeEvent.locationX);
        latestDraftRef.current = next;
        setDraft(next);
      },
      onPanResponderRelease: () => {
        onCommit(latestDraftRef.current);
      },
      onPanResponderTerminate: () => {
        onCommit(latestDraftRef.current);
      },
    })
  ).current;

  const stepBy = (delta: number) => {
    const next = normalizeTapSensitivity(draft + delta);
    latestDraftRef.current = next;
    setDraft(next);
    onCommit(next);
  };

  const pct = ((draft - 1) / 99) * 100;

  return (
    <View style={styles.container}>
      <View style={styles.topRow}>
        <Text style={styles.descriptor}>
          Seuil : <Text style={styles.descriptorAccent}>{describeSensitivity(draft)}</Text>
        </Text>
        <Text style={styles.percentValue}>{draft}%</Text>
      </View>

      <View style={styles.controlsRow}>
        <Pressable
          onPress={() => stepBy(-5)}
          style={({ pressed }) => [styles.stepBtn, pressed && { opacity: 0.7 }]}
          hitSlop={6}>
          <Minus color={MobilePalette.textSecondary} size={14} strokeWidth={2} />
        </Pressable>

        <View
          style={styles.trackTouchArea}
          onLayout={(e) => {
            trackWidthRef.current = Math.max(1, e.nativeEvent.layout.width);
          }}
          {...panResponder.panHandlers}>
          <View style={styles.trackBackground} pointerEvents="none">
            <View style={[styles.trackFill, { width: `${pct}%` }]} />
          </View>
          <View
            pointerEvents="none"
            style={[styles.thumb, { left: `${pct}%`, marginLeft: -10 }]}
          />
        </View>

        <Pressable
          onPress={() => stepBy(5)}
          style={({ pressed }) => [styles.stepBtn, pressed && { opacity: 0.7 }]}
          hitSlop={6}>
          <Plus color={MobilePalette.textSecondary} size={14} strokeWidth={2} />
        </Pressable>
      </View>

      <View style={styles.scaleRow}>
        <Text style={styles.scaleLabel}>Ferme (1%)</Text>
        <Text style={styles.scaleLabel}>Normale</Text>
        <Text style={styles.scaleLabel}>Légère (100%)</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    gap: 8,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
  },
  descriptor: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 12.5,
  },
  descriptorAccent: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodySemiBold,
  },
  percentValue: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 16,
    fontVariant: ['tabular-nums'],
  },
  controlsRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  stepBtn: {
    width: 32,
    height: 32,
    borderRadius: 10,
    backgroundColor: 'rgba(255, 255, 255, 0.05)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.08)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  trackTouchArea: {
    flex: 1,
    height: 36,
    justifyContent: 'center',
  },
  trackBackground: {
    height: 6,
    width: '100%',
    borderRadius: 999,
    backgroundColor: 'rgba(255, 255, 255, 0.10)',
    overflow: 'hidden',
  },
  trackFill: {
    height: '100%',
    borderRadius: 999,
    backgroundColor: MobilePalette.primary,
  },
  thumb: {
    position: 'absolute',
    width: 20,
    height: 20,
    borderRadius: 10,
    backgroundColor: MobilePalette.gold,
    borderWidth: 2,
    borderColor: '#080A09',
  },
  scaleRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  scaleLabel: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
  },
});
