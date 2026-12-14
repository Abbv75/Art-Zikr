import React, { type ComponentRef, type ReactNode, type RefObject } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import { RefreshCw, Watch } from 'lucide-react-native';

import { LiquidGlassSurface } from './LiquidGlassSurface';
import { usePrayerWatch } from '@/src/context/PrayerWatchContext';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';

interface AppHeaderProps {
  title: string;
  subtitle: string;
  subtitleIcon?: ReactNode;
  blurTargetRef: RefObject<ComponentRef<typeof View> | null>;
}

/**
 * Shared architectural glass header rendered across all tabs above scrollable content.
 */
export function AppHeader({
  title,
  subtitle,
  subtitleIcon,
  blurTargetRef,
}: AppHeaderProps) {
  const { watchName, isSyncing, forceWatchSync } = usePrayerWatch();

  const watchShortLabel = watchName
    ? watchName.replace('Galaxy ', '').replace(/\s*\([^)]*\)/, '').trim() || 'Watch 5'
    : 'Hors ligne';

  return (
    <View style={styles.wrapper}>
      <View style={styles.row}>
        <View style={styles.titleBlock}>
          <Text style={styles.title} numberOfLines={1}>
            {title}
          </Text>
          <View style={styles.subtitleRow}>
            {subtitleIcon}
            <Text style={styles.subtitle} numberOfLines={1}>
              {subtitle}
            </Text>
          </View>
        </View>

        <Pressable
          onPress={forceWatchSync}
          disabled={isSyncing}
          style={({ pressed }) => [pressed && { opacity: 0.78 }]}>
          <LiquidGlassSurface
            blurTargetRef={blurTargetRef}
            variant={watchName ? 'emerald' : 'neutral'}
            borderRadius={999}
            intensity={24}
            interactive
            contentStyle={styles.watchPillContent}>
            <View
              style={[
                styles.statusDot,
                { backgroundColor: watchName ? MobilePalette.primary : MobilePalette.textMuted },
              ]}
            />
            <Watch
              color={watchName ? MobilePalette.text : MobilePalette.textSecondary}
              size={14}
              strokeWidth={1.8}
            />
            <Text style={styles.watchPillText}>{watchShortLabel}</Text>
            <RefreshCw
              color={watchName ? MobilePalette.primarySoft : MobilePalette.textMuted}
              size={12}
              strokeWidth={1.8}
              style={isSyncing ? { opacity: 0.4 } : undefined}
            />
          </LiquidGlassSurface>
        </Pressable>
      </View>

      {/* Tapered architectural hairline fading at both edges */}
      <LinearGradient
        colors={[
          'rgba(255, 255, 255, 0)',
          'rgba(223, 197, 142, 0.14)',
          'rgba(255, 255, 255, 0.08)',
          'rgba(255, 255, 255, 0)',
        ]}
        locations={[0, 0.25, 0.75, 1]}
        start={{ x: 0, y: 0.5 }}
        end={{ x: 1, y: 0.5 }}
        style={styles.hairline}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  wrapper: {
    paddingHorizontal: 20,
    paddingTop: 10,
    paddingBottom: 2,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
    paddingBottom: 12,
  },
  titleBlock: {
    flex: 1,
    gap: 3,
  },
  title: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.displaySemiBold,
    fontSize: 21,
    letterSpacing: -0.3,
  },
  subtitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  subtitle: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 12,
  },
  watchPillContent: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 8,
  },
  statusDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  watchPillText: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  hairline: {
    height: 1,
    width: '100%',
  },
});
