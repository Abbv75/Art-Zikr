import React from 'react';
import { Tabs } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { BookOpen, CalendarDays, Clock, Hand, Settings } from 'lucide-react-native';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';

export default function TabLayout() {
  const insets = useSafeAreaInsets();
  const bottomPad = Math.max(insets.bottom, 18);

  return (
    <Tabs
      screenOptions={{
        headerShown: false,
        tabBarActiveTintColor: MobilePalette.primary,
        tabBarInactiveTintColor: MobilePalette.textMuted,
        tabBarLabelStyle: {
          fontFamily: MobileFonts.bodyMedium,
          fontSize: 11,
          marginTop: 2,
        },
        tabBarStyle: {
          backgroundColor: '#070908',
          borderTopColor: 'rgba(255, 255, 255, 0.07)',
          borderTopWidth: 1,
          height: 58 + bottomPad,
          paddingBottom: bottomPad,
          paddingTop: 8,
        },
      }}>
      <Tabs.Screen
        name="index"
        options={{
          title: 'Prières',
          tabBarIcon: ({ color, size }) => <Clock color={color} size={size - 3} strokeWidth={1.8} />,
        }}
      />
      <Tabs.Screen
        name="jeune"
        options={{
          title: 'Jeûne',
          tabBarIcon: ({ color, size }) => (
            <CalendarDays color={color} size={size - 3} strokeWidth={1.8} />
          ),
        }}
      />
      <Tabs.Screen
        name="zikr"
        options={{
          title: 'Zikiri',
          tabBarIcon: ({ color, size }) => <Hand color={color} size={size - 3} strokeWidth={1.8} />,
        }}
      />
      <Tabs.Screen
        name="coran"
        options={{
          title: 'Coran',
          tabBarIcon: ({ color, size }) => (
            <BookOpen color={color} size={size - 3} strokeWidth={1.8} />
          ),
        }}
      />
      <Tabs.Screen
        name="settings"
        options={{
          title: 'Réglages',
          tabBarIcon: ({ color, size }) => <Settings color={color} size={size - 3} strokeWidth={1.8} />,
        }}
      />
    </Tabs>
  );
}
