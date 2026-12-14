import React from 'react';
import { StyleSheet, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';

import { GoldDustLayer } from './GoldDustLayer';

/**
 * Seamless atmospheric backdrop rendered inside `BlurTargetView`.
 * Uses full-bleed linear washes fading strictly to 0 at every perimeter
 * (no clipped radial boxes or circular disk edges) so frosted glass cards
 * refract subtle depth with clean architectural restraint.
 */
export function AmbientGlassBackdrop() {
  return (
    <View style={styles.container} pointerEvents="none">
      {/* Deep obsidian base gradient */}
      <LinearGradient
        colors={['#0A0D0C', '#070908', '#050706']}
        locations={[0, 0.52, 1]}
        start={{ x: 0.2, y: 0 }}
        end={{ x: 0.8, y: 1 }}
        style={StyleSheet.absoluteFill}
      />

      {/* Whisper-quiet top atmospheric sage sheen fading completely to 0 */}
      <LinearGradient
        colors={[
          'rgba(92, 196, 154, 0.11)',
          'rgba(92, 196, 154, 0.04)',
          'rgba(92, 196, 154, 0)',
        ]}
        locations={[0, 0.45, 1]}
        start={{ x: 0.5, y: 0 }}
        end={{ x: 0.5, y: 0.55 }}
        style={StyleSheet.absoluteFill}
      />

      {/* Soft diagonal champagne ambient light passing quietly behind cards */}
      <LinearGradient
        colors={[
          'rgba(223, 197, 142, 0)',
          'rgba(223, 197, 142, 0.065)',
          'rgba(223, 197, 142, 0.025)',
          'rgba(223, 197, 142, 0)',
        ]}
        locations={[0, 0.26, 0.62, 1]}
        start={{ x: 0.9, y: 0.08 }}
        end={{ x: 0.1, y: 0.88 }}
        style={StyleSheet.absoluteFill}
      />

      {/* Fine champagne micro-glints drifted quietly behind the glass cards */}
      <GoldDustLayer count={22} intensity={0.78} />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    overflow: 'hidden',
    backgroundColor: '#070908',
  },
});
