import React, { type ComponentRef, type ReactNode, type RefObject } from 'react';
import { Platform, StyleSheet, View, type StyleProp, type ViewStyle } from 'react-native';
import { BlurView } from 'expo-blur';
import { GlassView, isLiquidGlassAvailable, type GlassStyle } from 'expo-glass-effect';
import { LinearGradient } from 'expo-linear-gradient';

export type LiquidGlassVariant = 'neutral' | 'emerald' | 'gold' | 'danger';

interface LiquidGlassSurfaceProps {
  children: ReactNode;
  blurTargetRef?: RefObject<ComponentRef<typeof View> | null>;
  variant?: LiquidGlassVariant;
  borderRadius?: number;
  intensity?: number;
  interactive?: boolean;
  glassStyle?: GlassStyle;
  style?: StyleProp<ViewStyle>;
  contentStyle?: StyleProp<ViewStyle>;
}

interface VariantPalette {
  iosTint: string;
  bodyGradient: readonly [string, string, string];
  sheenGradient: readonly [string, string, string, string];
  topRim: string;
  sideRim: string;
  bottomRim: string;
}

const VARIANT_PALETTES: Record<LiquidGlassVariant, VariantPalette> = {
  neutral: {
    iosTint: 'rgba(18, 22, 21, 0.45)',
    bodyGradient: [
      'rgba(26, 31, 29, 0.56)',
      'rgba(15, 19, 18, 0.72)',
      'rgba(10, 13, 12, 0.84)',
    ],
    sheenGradient: [
      'rgba(255, 255, 255, 0.055)',
      'rgba(255, 255, 255, 0.02)',
      'rgba(255, 255, 255, 0)',
      'rgba(255, 255, 255, 0)',
    ],
    topRim: 'rgba(255, 255, 255, 0.16)',
    sideRim: 'rgba(255, 255, 255, 0.08)',
    bottomRim: 'rgba(255, 255, 255, 0.04)',
  },
  emerald: {
    iosTint: 'rgba(18, 38, 31, 0.48)',
    bodyGradient: [
      'rgba(22, 42, 35, 0.58)',
      'rgba(14, 27, 23, 0.74)',
      'rgba(10, 18, 15, 0.85)',
    ],
    sheenGradient: [
      'rgba(134, 223, 185, 0.08)',
      'rgba(92, 196, 154, 0.025)',
      'rgba(92, 196, 154, 0)',
      'rgba(92, 196, 154, 0)',
    ],
    topRim: 'rgba(134, 223, 185, 0.30)',
    sideRim: 'rgba(92, 196, 154, 0.16)',
    bottomRim: 'rgba(92, 196, 154, 0.07)',
  },
  gold: {
    iosTint: 'rgba(28, 25, 19, 0.48)',
    bodyGradient: [
      'rgba(27, 26, 22, 0.58)',
      'rgba(16, 19, 18, 0.74)',
      'rgba(11, 13, 12, 0.86)',
    ],
    sheenGradient: [
      'rgba(223, 197, 142, 0.075)',
      'rgba(223, 197, 142, 0.02)',
      'rgba(223, 197, 142, 0)',
      'rgba(223, 197, 142, 0)',
    ],
    topRim: 'rgba(223, 197, 142, 0.28)',
    sideRim: 'rgba(255, 255, 255, 0.09)',
    bottomRim: 'rgba(223, 197, 142, 0.06)',
  },
  danger: {
    iosTint: 'rgba(46, 18, 22, 0.52)',
    bodyGradient: [
      'rgba(46, 20, 24, 0.62)',
      'rgba(30, 14, 17, 0.78)',
      'rgba(20, 10, 12, 0.88)',
    ],
    sheenGradient: [
      'rgba(252, 165, 165, 0.08)',
      'rgba(252, 165, 165, 0.02)',
      'rgba(252, 165, 165, 0)',
      'rgba(252, 165, 165, 0)',
    ],
    topRim: 'rgba(252, 165, 165, 0.28)',
    sideRim: 'rgba(248, 113, 113, 0.16)',
    bottomRim: 'rgba(248, 113, 113, 0.08)',
  },
};

/**
 * Refined smoked-crystal Liquid Glass / Android Hardware Blur surface.
 * Uses continuous full-bleed sheen gradients so there are zero hard rectangular cutoffs.
 */
export function LiquidGlassSurface({
  children,
  blurTargetRef,
  variant = 'neutral',
  borderRadius = 20,
  intensity = 28,
  interactive = false,
  glassStyle = 'regular',
  style,
  contentStyle,
}: LiquidGlassSurfaceProps) {
  const palette = VARIANT_PALETTES[variant];
  const useNativeLiquidGlass = Platform.OS === 'ios' && isLiquidGlassAvailable();

  return (
    <View style={[styles.outerShell, { borderRadius }, style]}>
      {useNativeLiquidGlass ? (
        <GlassView
          glassEffectStyle={glassStyle}
          tintColor={palette.iosTint}
          colorScheme="dark"
          isInteractive={interactive}
          style={[StyleSheet.absoluteFill, { borderRadius }]}
          pointerEvents="none"
        />
      ) : (
        <BlurView
          blurMethod={blurTargetRef ? 'dimezisBlurViewSdk31Plus' : 'none'}
          blurTarget={blurTargetRef}
          intensity={intensity}
          tint="dark"
          style={[StyleSheet.absoluteFill, { borderRadius }]}
          pointerEvents="none"
        />
      )}

      {/* Deep smoked-obsidian glass fill */}
      <LinearGradient
        colors={palette.bodyGradient}
        locations={[0, 0.45, 1]}
        start={{ x: 0.1, y: 0 }}
        end={{ x: 0.9, y: 1 }}
        style={[StyleSheet.absoluteFill, { borderRadius }]}
        pointerEvents="none"
      />

      {/* Full-bleed continuous top-edge light fade (no clipped box mid-card) */}
      <LinearGradient
        colors={palette.sheenGradient}
        locations={[0, 0.28, 0.68, 1]}
        start={{ x: 0.3, y: 0 }}
        end={{ x: 0.7, y: 1 }}
        style={[StyleSheet.absoluteFill, { borderRadius }]}
        pointerEvents="none"
      />

      {/* Single razor-thin directional glass rim */}
      <View
        pointerEvents="none"
        style={[
          styles.rimBorder,
          {
            borderRadius,
            borderTopColor: palette.topRim,
            borderLeftColor: palette.sideRim,
            borderRightColor: palette.sideRim,
            borderBottomColor: palette.bottomRim,
          },
        ]}
      />

      <View style={contentStyle}>{children}</View>
    </View>
  );
}

const styles = StyleSheet.create({
  outerShell: {
    position: 'relative',
    overflow: 'hidden',
    elevation: 4,
    shadowColor: '#000000',
    shadowOffset: { width: 0, height: 8 },
    shadowOpacity: 0.28,
    shadowRadius: 16,
  },
  rimBorder: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    borderWidth: 1,
  },
});
