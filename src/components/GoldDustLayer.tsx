import React, { useEffect, useMemo, useRef } from 'react';
import { Animated, Easing, StyleSheet, View } from 'react-native';

interface GoldDustLayerProps {
  /** Number of fine floating champagne-gold micro-glints */
  count?: number;
  /** Maximum opacity multiplier */
  intensity?: number;
}

interface ParticleSpec {
  leftPct: number;
  topPct: number;
  size: number;
  driftY: number;
  driftX: number;
  duration: number;
  delay: number;
  baseOpacity: number;
  isBright: boolean;
}

function createParticles(count: number): ParticleSpec[] {
  const specs: ParticleSpec[] = [];
  for (let i = 0; i < count; i++) {
    const seed1 = ((i * 37 + 13) % 97) / 97;
    const seed2 = ((i * 53 + 29) % 89) / 89;
    const seed3 = ((i * 71 + 7) % 83) / 83;
    specs.push({
      leftPct: 6 + seed1 * 88,
      topPct: 8 + seed2 * 84,
      size: 1.2 + seed3 * 1.4,
      driftY: -(8 + seed2 * 14),
      driftX: (seed1 - 0.5) * 10,
      duration: 3400 + Math.round(seed3 * 3000),
      delay: Math.round(seed1 * 2000),
      baseOpacity: 0.14 + seed3 * 0.34,
      isBright: i % 4 === 0,
    });
  }
  return specs;
}

function GoldParticle({ spec, intensity }: { spec: ParticleSpec; intensity: number }) {
  const progress = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    const anim = Animated.loop(
      Animated.sequence([
        Animated.delay(spec.delay),
        Animated.timing(progress, {
          toValue: 1,
          duration: spec.duration,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(progress, {
          toValue: 0,
          duration: spec.duration,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ])
    );
    anim.start();
    return () => anim.stop();
  }, [progress, spec.delay, spec.duration]);

  const translateY = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [0, spec.driftY],
  });
  const translateX = progress.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [0, spec.driftX, 0],
  });
  const opacity = progress.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [
      spec.baseOpacity * 0.25 * intensity,
      spec.baseOpacity * intensity,
      spec.baseOpacity * 0.25 * intensity,
    ],
  });

  return (
    <Animated.View
      style={[
        styles.particle,
        {
          left: `${spec.leftPct}%`,
          top: `${spec.topPct}%`,
          width: spec.size,
          height: spec.size,
          borderRadius: spec.size / 2,
          backgroundColor: spec.isBright ? '#F6E5BE' : '#DFC58E',
          opacity,
          transform: [{ translateY }, { translateX }],
        },
      ]}
    />
  );
}

/**
 * Restrained animated champagne-gold micro-dust rendered discreetly in the backdrop.
 */
export function GoldDustLayer({
  count = 20,
  intensity = 0.75,
}: GoldDustLayerProps) {
  const particles = useMemo(() => createParticles(count), [count]);

  return (
    <View style={styles.container} pointerEvents="none">
      {particles.map((spec, index) => (
        <GoldParticle key={index} spec={spec} intensity={intensity} />
      ))}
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
  },
  particle: {
    position: 'absolute',
  },
});
