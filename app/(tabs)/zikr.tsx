import React, { type ComponentRef, useMemo, useRef, useState } from 'react';
import {
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { BlurTargetView } from 'expo-blur';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Plus, Repeat, RotateCcw, Trash2, X } from 'lucide-react-native';
import { AmbientGlassBackdrop } from '@/src/components/AmbientGlassBackdrop';
import { AppHeader } from '@/src/components/AppHeader';
import { LiquidGlassSurface } from '@/src/components/LiquidGlassSurface';
import { usePrayerWatch } from '@/src/context/PrayerWatchContext';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';
import { DEFAULT_ZIKR_ITEMS, ZikrItem } from '@/src/types/prayer';

const TARGET_PRESETS = [10, 33, 99, 100] as const;

export default function ZikrScreen() {
  const { zikrItems, zikrSessions, updateZikrItems } = usePrayerWatch();
  const backdropRef = useRef<ComponentRef<typeof View> | null>(null);
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [labelInput, setLabelInput] = useState('');
  const [arabicInput, setArabicInput] = useState('');
  const [selectedTarget, setSelectedTarget] = useState<number>(33);

  const todayCount = useMemo(() => {
    const startOfDay = new Date();
    startOfDay.setHours(0, 0, 0, 0);
    return zikrSessions
      .filter((s) => s.endedAt >= startOfDay.getTime())
      .reduce((sum, s) => sum + s.count, 0);
  }, [zikrSessions]);

  const handleAddZikr = async () => {
    const trimmed = labelInput.trim();
    if (!trimmed) return;
    const item: ZikrItem = {
      id: `custom_${Date.now()}`,
      label: trimmed,
      arabic: arabicInput.trim() || trimmed,
      defaultTarget: selectedTarget,
    };
    await updateZikrItems([...zikrItems, item]);
    setLabelInput('');
    setArabicInput('');
    setSelectedTarget(33);
    setIsAddModalOpen(false);
  };

  const closeAddModal = () => {
    setIsAddModalOpen(false);
  };

  const handleChangeItemTarget = async (id: string, nextTarget: number) => {
    const safeTarget = Math.max(1, Math.min(999, nextTarget));
    await updateZikrItems(
      zikrItems.map((item) => (item.id === id ? { ...item, defaultTarget: safeTarget } : item))
    );
  };

  const handleDeleteZikr = async (id: string) => {
    if (zikrItems.length <= 1) return;
    await updateZikrItems(zikrItems.filter((item) => item.id !== id));
  };

  const handleResetDefault = async () => {
    await updateZikrItems(DEFAULT_ZIKR_ITEMS);
  };

  const totalCycleTarget = useMemo(
    () => zikrItems.reduce((sum, item) => sum + (item.defaultTarget > 0 ? item.defaultTarget : 0), 0),
    [zikrItems]
  );

  return (
    <View style={styles.root}>
      <BlurTargetView ref={backdropRef} style={styles.backdropTarget}>
        <AmbientGlassBackdrop />
      </BlurTargetView>

      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <AppHeader
          title="Zikiri & Tasbih"
          subtitle="Cycle synchronisé avec la montre"
          subtitleIcon={<Repeat color={MobilePalette.textMuted} size={12} strokeWidth={1.8} />}
          blurTargetRef={backdropRef}
        />

        <ScrollView
          style={styles.container}
          contentContainerStyle={styles.content}
          showsVerticalScrollIndicator={false}>
        {/* Hero Summary */}
        <LiquidGlassSurface
          blurTargetRef={backdropRef}
          variant="gold"
          borderRadius={22}
          intensity={28}
          contentStyle={styles.summaryContent}>
          <Text style={styles.summaryTitle}>Total Zikiri aujourd'hui</Text>
          <Text style={styles.summaryValue}>{todayCount}</Text>
          <Text style={styles.summaryHint}>
            Cycle : {zikrItems.map((i) => i.defaultTarget).join(' · ')} ({totalCycleTarget} au total)
          </Text>
        </LiquidGlassSurface>

        {/* Cycle Steps */}
        <View style={styles.sectionBlock}>
          <View style={styles.headerRow}>
            <Text style={styles.sectionTitle}>Étapes du cycle</Text>
            <View style={styles.headerActions}>
              <Pressable
                style={({ pressed }) => [styles.resetDefaultBtn, pressed && { opacity: 0.75 }]}
                onPress={handleResetDefault}>
                <RotateCcw color={MobilePalette.textSecondary} size={12.5} strokeWidth={1.8} />
                <Text style={styles.resetDefaultText}>33/33/33</Text>
              </Pressable>
              <Pressable
                style={({ pressed }) => [styles.openAddBtn, pressed && { opacity: 0.75 }]}
                onPress={() => setIsAddModalOpen(true)}>
                <Plus color={MobilePalette.primarySoft} size={13.5} strokeWidth={2} />
                <Text style={styles.openAddText}>Ajouter</Text>
              </Pressable>
            </View>
          </View>

          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="neutral"
            borderRadius={18}
            intensity={28}>
            {zikrItems.map((item, idx) => {
              const isLast = idx === zikrItems.length - 1;
              return (
                <View key={item.id}>
                  <View style={styles.zikrRow}>
                    <View style={styles.zikrRowTop}>
                      <View style={{ flex: 1 }}>
                        <Text style={styles.zikrLabel}>
                          {idx + 1}. {item.label}
                        </Text>
                        <Text style={styles.zikrMeta}>{item.arabic}</Text>
                      </View>
                      {zikrItems.length > 1 ? (
                        <Pressable
                          onPress={() => handleDeleteZikr(item.id)}
                          style={styles.deleteBtn}>
                          <Trash2 color={MobilePalette.dangerText} size={16} strokeWidth={1.8} />
                        </Pressable>
                      ) : null}
                    </View>

                    <View style={styles.targetRow}>
                      {TARGET_PRESETS.map((preset) => {
                        const active = item.defaultTarget === preset;
                        return (
                          <Pressable
                            key={preset}
                            style={[styles.miniPreset, active && styles.miniPresetActive]}
                            onPress={() => handleChangeItemTarget(item.id, preset)}>
                            <Text
                              style={[
                                styles.miniPresetText,
                                active && styles.miniPresetTextActive,
                              ]}>
                              {preset}
                            </Text>
                          </Pressable>
                        );
                      })}
                      <TextInput
                        style={styles.customTargetInput}
                        keyboardType="number-pad"
                        value={String(item.defaultTarget)}
                        onChangeText={(txt) => {
                          const parsed = parseInt(txt.replace(/[^0-9]/g, ''), 10);
                          if (!Number.isNaN(parsed) && parsed > 0) {
                            handleChangeItemTarget(item.id, parsed);
                          }
                        }}
                      />
                    </View>
                  </View>
                  {!isLast ? <View style={styles.insetDivider} /> : null}
                </View>
              );
            })}
          </LiquidGlassSurface>
        </View>

        {/* Recent History */}
        <View style={styles.sectionBlock}>
          <Text style={styles.sectionTitle}>Historique récent</Text>
          <LiquidGlassSurface
            blurTargetRef={backdropRef}
            variant="neutral"
            borderRadius={18}
            intensity={28}>
            {zikrSessions.length === 0 ? (
              <View style={styles.emptyBox}>
                <Text style={styles.emptyText}>
                  Aucune session reçue de la montre pour le moment.
                </Text>
              </View>
            ) : (
              zikrSessions.slice(0, 20).map((session, idx, arr) => {
                const isLast = idx === arr.length - 1;
                return (
                  <View key={session.id}>
                    <View style={styles.sessionRow}>
                      <View style={{ flex: 1, paddingRight: 12 }}>
                        <Text style={styles.zikrLabel}>{session.zikrLabel}</Text>
                        <Text style={styles.zikrMeta}>
                          {new Date(session.endedAt).toLocaleString('fr-FR')} · {session.source}
                        </Text>
                      </View>
                      <Text style={styles.sessionCount}>{session.count}</Text>
                    </View>
                    {!isLast ? <View style={styles.insetDivider} /> : null}
                  </View>
                );
              })
            )}
          </LiquidGlassSurface>
        </View>
        </ScrollView>
      </SafeAreaView>

      {/* Modal: Ajouter une étape */}
      <Modal
        visible={isAddModalOpen}
        transparent
        animationType="fade"
        statusBarTranslucent
        onRequestClose={closeAddModal}>
        <KeyboardAvoidingView
          behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
          style={styles.modalOverlay}>
          <Pressable style={styles.modalBackdropPress} onPress={closeAddModal}>
            <View style={styles.modalScrim} />
          </Pressable>

          <LiquidGlassSurface
            variant="neutral"
            borderRadius={22}
            intensity={30}
            style={styles.modalCard}
            contentStyle={styles.cardContent}>
            <View style={styles.modalHeader}>
              <Text style={styles.modalTitle}>Nouvelle étape Zikiri</Text>
              <Pressable
                onPress={closeAddModal}
                hitSlop={10}
                style={({ pressed }) => [styles.closeBtn, pressed && { opacity: 0.7 }]}>
                <X color={MobilePalette.textSecondary} size={18} strokeWidth={1.8} />
              </Pressable>
            </View>

            <TextInput
              style={styles.input}
              placeholder="Nom (ex. Astaghfirullah)"
              placeholderTextColor={MobilePalette.textMuted}
              value={labelInput}
              onChangeText={setLabelInput}
              autoFocus
            />
            <TextInput
              style={styles.input}
              placeholder="Texte arabe (optionnel)"
              placeholderTextColor={MobilePalette.textMuted}
              value={arabicInput}
              onChangeText={setArabicInput}
            />

            <Text style={styles.modalLabel}>Objectif par défaut</Text>
            <View style={styles.presetRow}>
              {TARGET_PRESETS.map((target) => {
                const active = selectedTarget === target;
                return (
                  <Pressable
                    key={target}
                    style={[styles.presetBtn, active && styles.presetBtnActive]}
                    onPress={() => setSelectedTarget(target)}>
                    <Text style={[styles.presetText, active && styles.presetTextActive]}>
                      {target}
                    </Text>
                  </Pressable>
                );
              })}
            </View>

            <Pressable
              onPress={handleAddZikr}
              disabled={!labelInput.trim()}
              style={({ pressed }) => [
                !labelInput.trim() && { opacity: 0.45 },
                pressed && { opacity: 0.8 },
              ]}>
              <LiquidGlassSurface
                variant="emerald"
                borderRadius={12}
                intensity={24}
                interactive
                contentStyle={styles.addBtnContent}>
                <Plus color={MobilePalette.primarySoft} size={17} strokeWidth={2} />
                <Text style={styles.addBtnText}>Ajouter et synchroniser</Text>
              </LiquidGlassSurface>
            </Pressable>
          </LiquidGlassSurface>
        </KeyboardAvoidingView>
      </Modal>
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
    gap: 20,
  },
  summaryContent: {
    paddingVertical: 20,
    paddingHorizontal: 20,
    alignItems: 'center',
  },
  summaryTitle: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12.5,
  },
  summaryValue: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 48,
    lineHeight: 54,
    letterSpacing: -1.5,
    fontVariant: ['tabular-nums'],
    marginVertical: 4,
  },
  summaryHint: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12.5,
    textAlign: 'center',
  },
  sectionBlock: {
    gap: 10,
  },
  headerRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingHorizontal: 2,
  },
  sectionTitle: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
  headerActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  resetDefaultBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.08)',
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 999,
  },
  resetDefaultText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 11.5,
  },
  openAddBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    backgroundColor: 'rgba(92, 196, 154, 0.14)',
    borderWidth: 1,
    borderColor: 'rgba(92, 196, 154, 0.32)',
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 999,
  },
  openAddText: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11.5,
  },
  zikrRow: {
    paddingHorizontal: 18,
    paddingVertical: 14,
    gap: 10,
  },
  zikrRowTop: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  zikrLabel: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 15,
  },
  zikrMeta: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 12,
    marginTop: 2,
  },
  deleteBtn: {
    padding: 6,
  },
  targetRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 7,
  },
  miniPreset: {
    flex: 1,
    paddingVertical: 7,
    borderRadius: 9,
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.06)',
    alignItems: 'center',
  },
  miniPresetActive: {
    backgroundColor: 'rgba(92, 196, 154, 0.15)',
    borderColor: 'rgba(92, 196, 154, 0.36)',
  },
  miniPresetText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
    fontVariant: ['tabular-nums'],
  },
  miniPresetTextActive: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyBold,
  },
  customTargetInput: {
    width: 52,
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.08)',
    color: MobilePalette.text,
    borderRadius: 9,
    paddingVertical: 6,
    textAlign: 'center',
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
    fontVariant: ['tabular-nums'],
  },
  insetDivider: {
    height: 1,
    marginHorizontal: 18,
    backgroundColor: 'rgba(255, 255, 255, 0.055)',
  },
  cardContent: {
    padding: 16,
    gap: 11,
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
  presetRow: {
    flexDirection: 'row',
    gap: 8,
  },
  presetBtn: {
    flex: 1,
    paddingVertical: 9,
    borderRadius: 10,
    backgroundColor: 'rgba(255, 255, 255, 0.04)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.06)',
    alignItems: 'center',
  },
  presetBtnActive: {
    backgroundColor: 'rgba(92, 196, 154, 0.15)',
    borderColor: 'rgba(92, 196, 154, 0.36)',
  },
  presetText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 13,
    fontVariant: ['tabular-nums'],
  },
  presetTextActive: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyBold,
  },
  addBtnContent: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 13,
  },
  addBtnText: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 14,
  },
  emptyBox: {
    padding: 18,
  },
  emptyText: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 13,
  },
  sessionRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingHorizontal: 18,
    paddingVertical: 13,
  },
  sessionCount: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 17,
    fontVariant: ['tabular-nums'],
  },
  modalOverlay: {
    flex: 1,
    justifyContent: 'center',
    paddingHorizontal: 20,
  },
  modalBackdropPress: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
  },
  modalScrim: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    backgroundColor: 'rgba(4, 6, 5, 0.88)',
  },
  modalCard: {
    width: '100%',
    backgroundColor: '#101413',
  },
  modalHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 2,
  },
  modalTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 16,
  },
  modalLabel: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
    marginTop: 2,
  },
  closeBtn: {
    width: 32,
    height: 32,
    borderRadius: 16,
    backgroundColor: 'rgba(255, 255, 255, 0.06)',
    alignItems: 'center',
    justifyContent: 'center',
  },
});
