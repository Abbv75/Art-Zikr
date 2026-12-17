import React, { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Modal,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Download,
  Eye,
  EyeOff,
  Minus,
  Pause,
  Play,
  Plus,
  Repeat,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Square,
  Watch,
  X,
} from 'lucide-react-native';
import { QuranTransferProgressEvent } from '../../../modules/wear-sync';
import { getReciterMeta } from '../../data/surahs';
import { BASMALA_ARABIC, fetchSurahText } from '../../services/quranService';
import { MobileFonts, MobilePalette } from '../../theme/tokens';
import {
  AyahContent,
  QuranPauseMode,
  QuranPlaybackState,
  ReciterId,
  SurahMeta,
  SurahTextBundle,
} from '../../types/quran';

const REPEAT_OPTIONS: Array<{ label: string; value: number }> = [
  { label: '×1', value: 1 },
  { label: '×3', value: 3 },
  { label: '×5', value: 5 },
  { label: '×7', value: 7 },
  { label: '×∞', value: 0 },
];

const PAUSE_OPTIONS: Array<{ label: string; value: QuranPauseMode }> = [
  { label: 'Aucune', value: 'none' },
  { label: '3s', value: '3s' },
  { label: '5s', value: '5s' },
  { label: '= Verset', value: 'match' },
];

interface SurahPlayerSheetProps {
  visible: boolean;
  surah: SurahMeta | null;
  reciterId: ReciterId;
  playback: QuranPlaybackState;
  hideText: boolean;
  isMemorized: boolean;
  isPhoneCached: boolean;
  isWatchCached: boolean;
  transfer: QuranTransferProgressEvent | null;
  onClose: () => void;
  onToggleHideText: () => void;
  onToggleMemorized: (surahNumber: number) => void;
  onPlaySurah: (
    surah: SurahMeta,
    hifz?: { fromAyah: number; toAyah: number; repeatPerAyah: number; pauseMode: QuranPauseMode },
    startAyah?: number
  ) => void;
  onTogglePlayPause: () => void;
  onNextAyah: () => void;
  onPreviousAyah: () => void;
  onJumpAyah: (ayah: number) => void;
  onStop: () => void;
  onUpdateHifz: (
    fromAyah: number,
    toAyah: number,
    repeatPerAyah: number,
    pauseMode: QuranPauseMode
  ) => void;
  onDownloadSurah: (surah: SurahMeta) => void;
  onSendToWatch: (surah: SurahMeta) => void;
}

export function SurahPlayerSheet({
  visible,
  surah,
  reciterId,
  playback,
  hideText,
  isMemorized,
  isPhoneCached,
  isWatchCached,
  transfer,
  onClose,
  onToggleHideText,
  onToggleMemorized,
  onPlaySurah,
  onTogglePlayPause,
  onNextAyah,
  onPreviousAyah,
  onJumpAyah,
  onStop,
  onUpdateHifz,
  onDownloadSurah,
  onSendToWatch,
}: SurahPlayerSheetProps) {
  const [textBundle, setTextBundle] = useState<SurahTextBundle | null>(null);
  const [loadingText, setLoadingText] = useState(false);
  const [textError, setTextError] = useState<string | null>(null);
  const [hifzOpen, setHifzOpen] = useState(false);
  const [peekedAyahs, setPeekedAyahs] = useState<Record<number, boolean>>({});

  // Local Hifz controls mirror active playback when same surah, or default to full surah
  const [fromAyah, setFromAyah] = useState(1);
  const [toAyah, setToAyah] = useState(1);
  const [repeatPerAyah, setRepeatPerAyah] = useState(1);
  const [pauseMode, setPauseMode] = useState<QuranPauseMode>('none');

  const listRef = useRef<FlatList<AyahContent>>(null);
  const isCurrentSurahActive = Boolean(
    surah && playback.isActive && playback.surahNumber === surah.number
  );

  useEffect(() => {
    if (!visible || !surah) return;
    setPeekedAyahs({});
    if (playback.isActive && playback.surahNumber === surah.number) {
      setFromAyah(playback.fromAyah);
      setToAyah(playback.toAyah);
      setRepeatPerAyah(playback.repeatPerAyah);
      setPauseMode(playback.pauseMode);
    } else {
      setFromAyah(1);
      setToAyah(surah.ayahCount);
      setRepeatPerAyah(1);
      setPauseMode('none');
    }
  }, [
    visible,
    surah?.number,
    surah?.ayahCount,
    playback.isActive,
    playback.surahNumber,
    playback.fromAyah,
    playback.toAyah,
    playback.repeatPerAyah,
    playback.pauseMode,
  ]);

  useEffect(() => {
    if (!visible || !surah) return;
    let cancelled = false;
    setLoadingText(true);
    setTextError(null);
    fetchSurahText(surah.number)
      .then((bundle) => {
        if (!cancelled) {
          setTextBundle(bundle);
          setLoadingText(false);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setTextError(err instanceof Error ? err.message : 'Erreur de chargement du texte');
          setLoadingText(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [visible, surah?.number]);

  // Auto-scroll to the active ayah while playing
  useEffect(() => {
    if (!visible || !isCurrentSurahActive || !textBundle?.ayahs.length) return;
    const targetIdx = playback.currentAyah - 1;
    if (targetIdx < 0 || targetIdx >= textBundle.ayahs.length) return;
    try {
      listRef.current?.scrollToIndex({
        index: targetIdx,
        animated: true,
        viewPosition: 0.3,
      });
    } catch {
      // Ignore initial layout race
    }
  }, [visible, isCurrentSurahActive, playback.currentAyah, textBundle?.ayahs.length]);

  if (!surah) return null;

  const reciter = getReciterMeta(isCurrentSurahActive ? playback.reciterId : reciterId);
  const isTransferringThis =
    transfer != null && transfer.surahNumber === surah.number && transfer.reciterId === reciterId;

  const applyHifz = (
    nextFrom: number,
    nextTo: number,
    nextRepeat: number,
    nextPause: QuranPauseMode
  ) => {
    const safeFrom = Math.max(1, Math.min(surah.ayahCount, nextFrom));
    const safeTo = Math.max(safeFrom, Math.min(surah.ayahCount, nextTo));
    setFromAyah(safeFrom);
    setToAyah(safeTo);
    setRepeatPerAyah(nextRepeat);
    setPauseMode(nextPause);
    if (isCurrentSurahActive) {
      onUpdateHifz(safeFrom, safeTo, nextRepeat, nextPause);
    }
  };

  const handleAyahPress = (ayahNum: number) => {
    if (hideText) {
      setPeekedAyahs((prev) => ({ ...prev, [ayahNum]: !prev[ayahNum] }));
      return;
    }
    if (isCurrentSurahActive) {
      if (ayahNum < fromAyah || ayahNum > toAyah) {
        applyHifz(1, surah.ayahCount, repeatPerAyah, pauseMode);
      }
      onJumpAyah(ayahNum);
    } else {
      onPlaySurah(surah, { fromAyah, toAyah, repeatPerAyah, pauseMode }, ayahNum);
    }
  };

  const handlePlayMain = () => {
    if (isCurrentSurahActive) {
      onTogglePlayPause();
    } else {
      onPlaySurah(surah, { fromAyah, toAyah, repeatPerAyah, pauseMode });
    }
  };

  const activeAyahNumber = isCurrentSurahActive ? playback.currentAyah : 0;
  const repeatSummary =
    repeatPerAyah === 0 ? '×∞' : repeatPerAyah > 1 ? `×${repeatPerAyah}` : '×1';
  const isCustomHifz =
    fromAyah !== 1 || toAyah !== surah.ayahCount || repeatPerAyah !== 1 || pauseMode !== 'none';

  return (
    <Modal visible={visible} animationType="slide" presentationStyle="fullScreen" onRequestClose={onClose}>
      <SafeAreaView style={styles.root} edges={['top', 'bottom']}>
        {/* Header */}
        <View style={styles.header}>
          <Pressable onPress={onClose} style={styles.iconBtn} hitSlop={8}>
            <X color={MobilePalette.text} size={20} />
          </Pressable>

          <View style={styles.headerCenter}>
            <Text style={styles.headerTitle} numberOfLines={1}>
              {surah.number}. {surah.name}
            </Text>
            <Text style={styles.headerSub} numberOfLines={1}>
              {surah.arabicName} · {reciter.shortName}
            </Text>
          </View>

          <Pressable
            onPress={onToggleHideText}
            style={[styles.pillAction, hideText && styles.pillActionActive]}
            hitSlop={6}>
            {hideText ? (
              <Eye color={MobilePalette.bg} size={15} />
            ) : (
              <EyeOff color={MobilePalette.textSecondary} size={15} />
            )}
            <Text style={[styles.pillActionText, hideText && styles.pillActionTextActive]}>
              {hideText ? 'Afficher' : 'Masquer'}
            </Text>
          </Pressable>
        </View>

        {/* Action Strip: Loop badge + Offline + Watch transfer + Hifz toggle */}
        <View style={styles.actionStrip}>
          <View style={styles.loopChip}>
            <Repeat color={MobilePalette.gold} size={13} />
            <Text style={styles.loopChipText}>
              {isCurrentSurahActive ? `Tour #${playback.loopCount}` : 'Boucle infinie'}
            </Text>
          </View>

          <Pressable
            onPress={() => onToggleMemorized(surah.number)}
            style={[styles.stripBtn, isMemorized && styles.stripBtnDone]}>
            <CheckCircle2
              color={isMemorized ? MobilePalette.primary : MobilePalette.textSecondary}
              size={13}
            />
            <Text style={[styles.stripBtnText, isMemorized && styles.stripBtnTextDone]}>
              {isMemorized ? 'Mémorisée ✓' : 'Mémorisée ?'}
            </Text>
          </Pressable>

          <Pressable
            onPress={() => onDownloadSurah(surah)}
            disabled={isTransferringThis}
            style={[styles.stripBtn, isPhoneCached && styles.stripBtnDone]}>
            <Download
              color={isPhoneCached ? MobilePalette.primary : MobilePalette.textSecondary}
              size={13}
            />
            <Text style={[styles.stripBtnText, isPhoneCached && styles.stripBtnTextDone]}>
              {isTransferringThis && transfer?.kind === 'download'
                ? `${Math.round(transfer.progress * 100)}%`
                : isPhoneCached
                  ? 'Hors-ligne ✓'
                  : 'Télécharger'}
            </Text>
          </Pressable>

          <Pressable
            onPress={() => onSendToWatch(surah)}
            disabled={isTransferringThis}
            style={[styles.stripBtn, isWatchCached && styles.stripBtnWatch]}>
            <Watch
              color={isWatchCached ? MobilePalette.gold : MobilePalette.textSecondary}
              size={13}
            />
            <Text style={[styles.stripBtnText, isWatchCached && styles.stripBtnTextWatch]}>
              {isTransferringThis && transfer?.kind === 'watch'
                ? `${Math.round(transfer.progress * 100)}%`
                : isWatchCached
                  ? 'Montre ✓'
                  : 'Vers montre'}
            </Text>
          </Pressable>

          <Pressable
            onPress={() => setHifzOpen((v) => !v)}
            style={[styles.stripBtn, (hifzOpen || isCustomHifz) && styles.stripBtnHifz]}>
            <SlidersHorizontal
              color={hifzOpen || isCustomHifz ? MobilePalette.primary : MobilePalette.textSecondary}
              size={13}
            />
            <Text
              style={[
                styles.stripBtnText,
                (hifzOpen || isCustomHifz) && styles.stripBtnTextDone,
              ]}>
              Hifz {isCustomHifz ? `(${fromAyah}-${toAyah} ${repeatSummary})` : ''}
            </Text>
            {hifzOpen ? (
              <ChevronUp color={MobilePalette.primary} size={13} />
            ) : (
              <ChevronDown color={MobilePalette.textSecondary} size={13} />
            )}
          </Pressable>
        </View>

        {/* Collapsible Hifz Drawer */}
        {hifzOpen && (
          <View style={styles.hifzDrawer}>
            <View style={styles.hifzRow}>
              <Text style={styles.hifzLabel}>Plage de versets</Text>
              <Pressable
                onPress={() => applyHifz(1, surah.ayahCount, repeatPerAyah, pauseMode)}
                hitSlop={6}>
                <Text style={styles.hifzReset}>Toute la sourate</Text>
              </Pressable>
            </View>

            <View style={styles.rangeRow}>
              <View style={styles.stepperBox}>
                <Text style={styles.stepperCaption}>De</Text>
                <View style={styles.stepperControls}>
                  <Pressable
                    onPress={() => applyHifz(fromAyah - 1, toAyah, repeatPerAyah, pauseMode)}
                    style={styles.stepperBtn}>
                    <Minus color={MobilePalette.text} size={14} />
                  </Pressable>
                  <Text style={styles.stepperValue}>{fromAyah}</Text>
                  <Pressable
                    onPress={() =>
                      applyHifz(
                        Math.min(toAyah, fromAyah + 1),
                        toAyah,
                        repeatPerAyah,
                        pauseMode
                      )
                    }
                    style={styles.stepperBtn}>
                    <Plus color={MobilePalette.text} size={14} />
                  </Pressable>
                </View>
              </View>

              <View style={styles.stepperBox}>
                <Text style={styles.stepperCaption}>À</Text>
                <View style={styles.stepperControls}>
                  <Pressable
                    onPress={() =>
                      applyHifz(
                        fromAyah,
                        Math.max(fromAyah, toAyah - 1),
                        repeatPerAyah,
                        pauseMode
                      )
                    }
                    style={styles.stepperBtn}>
                    <Minus color={MobilePalette.text} size={14} />
                  </Pressable>
                  <Text style={styles.stepperValue}>{toAyah}</Text>
                  <Pressable
                    onPress={() => applyHifz(fromAyah, toAyah + 1, repeatPerAyah, pauseMode)}
                    style={styles.stepperBtn}>
                    <Plus color={MobilePalette.text} size={14} />
                  </Pressable>
                </View>
              </View>
            </View>

            <Text style={styles.hifzLabel}>Répétition par verset</Text>
            <View style={styles.chipRow}>
              {REPEAT_OPTIONS.map((opt) => {
                const selected = repeatPerAyah === opt.value;
                return (
                  <Pressable
                    key={opt.label}
                    onPress={() => applyHifz(fromAyah, toAyah, opt.value, pauseMode)}
                    style={[styles.hifzChip, selected && styles.hifzChipSelected]}>
                    <Text style={[styles.hifzChipText, selected && styles.hifzChipTextSelected]}>
                      {opt.label}
                    </Text>
                  </Pressable>
                );
              })}
            </View>

            <Text style={styles.hifzLabel}>Pause entre versets (pour répéter)</Text>
            <View style={styles.chipRow}>
              {PAUSE_OPTIONS.map((opt) => {
                const selected = pauseMode === opt.value;
                return (
                  <Pressable
                    key={opt.value}
                    onPress={() => applyHifz(fromAyah, toAyah, repeatPerAyah, opt.value)}
                    style={[styles.hifzChip, selected && styles.hifzChipSelected]}>
                    <Text style={[styles.hifzChipText, selected && styles.hifzChipTextSelected]}>
                      {opt.label}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          </View>
        )}

        {/* Synchronized Text Area */}
        <View style={styles.textContainer}>
          {loadingText ? (
            <View style={styles.centerState}>
              <ActivityIndicator color={MobilePalette.primary} size="large" />
              <Text style={styles.stateText}>Chargement du texte (Arabe · Phonétique · FR)…</Text>
            </View>
          ) : textError ? (
            <View style={styles.centerState}>
              <Text style={styles.errorText}>{textError}</Text>
              <Text style={styles.stateText}>
                L’audio en boucle fonctionne indépendamment du texte.
              </Text>
            </View>
          ) : (
            <FlatList
              ref={listRef}
              data={textBundle?.ayahs ?? []}
              keyExtractor={(item) => String(item.numberInSurah)}
              contentContainerStyle={styles.ayahListContent}
              onScrollToIndexFailed={() => {
                // Safe no-op when heights are still measuring
              }}
              ListHeaderComponent={
                textBundle?.hasBasmalaHeader ? (
                  <View style={styles.basmalaBox}>
                    <Text style={styles.basmalaText}>{BASMALA_ARABIC}</Text>
                  </View>
                ) : undefined
              }
              renderItem={({ item }) => {
                const isActive = item.numberInSurah === activeAyahNumber;
                const inHifzRange = item.numberInSurah >= fromAyah && item.numberInSurah <= toAyah;
                const isMasked = hideText && !peekedAyahs[item.numberInSurah];

                return (
                  <Pressable
                    onPress={() => handleAyahPress(item.numberInSurah)}
                    style={[
                      styles.ayahCard,
                      isActive && styles.ayahCardActive,
                      !inHifzRange && styles.ayahCardDimmed,
                    ]}>
                    <View style={styles.ayahTopRow}>
                      <View style={[styles.ayahBadge, isActive && styles.ayahBadgeActive]}>
                        <Text
                          style={[styles.ayahBadgeText, isActive && styles.ayahBadgeTextActive]}>
                          {item.numberInSurah}
                        </Text>
                      </View>
                      {isActive && (
                        <Text style={styles.playingTag}>
                          {playback.isPausedForRepeat
                            ? 'À vous de répéter…'
                            : playback.repeatPerAyah > 1
                              ? `Rép. ${playback.currentAyahRepeat}/${playback.repeatPerAyah}`
                              : playback.repeatPerAyah === 0
                                ? `Boucle ∞ · #${playback.currentAyahRepeat}`
                                : 'En lecture'}
                        </Text>
                      )}
                    </View>

                    {isMasked ? (
                      <View style={styles.maskedBox}>
                        <EyeOff color={MobilePalette.textMuted} size={15} />
                        <Text style={styles.maskedLabel}>
                          Texte masqué · touchez pour révéler ce verset
                        </Text>
                      </View>
                    ) : (
                      <>
                        <Text style={styles.arabicText}>{item.arabic}</Text>
                        {!!item.transliteration && (
                          <Text style={styles.translitText}>{item.transliteration}</Text>
                        )}
                        {!!item.french && <Text style={styles.frenchText}>{item.french}</Text>}
                      </>
                    )}
                  </Pressable>
                );
              }}
            />
          )}
        </View>

        {/* Bottom Transport Bar */}
        <View style={styles.transportBar}>
          <View style={styles.transportMeta}>
            <Text style={styles.transportStatus} numberOfLines={1}>
              {isCurrentSurahActive
                ? `Verset ${playback.currentAyah} / ${surah.ayahCount}  ·  Tour #${playback.loopCount}`
                : `${surah.ayahCount} versets · Prêt à tourner en boucle`}
            </Text>
            <Text style={styles.transportSub} numberOfLines={1}>
              {isCurrentSurahActive && playback.error
                ? playback.error
                : isCurrentSurahActive && playback.isPausedForRepeat
                  ? 'Pause de répétition active…'
                  : isCurrentSurahActive && playback.isBuffering
                    ? 'Mise en mémoire tampon…'
                    : isCurrentSurahActive
                      ? playback.source === 'offline'
                        ? 'Lecture hors-ligne · arrière-plan actif'
                        : 'Streaming · arrière-plan actif'
                      : `Plage ${fromAyah}→${toAyah} · ${repeatSummary}`}
            </Text>
          </View>

          <View style={styles.transportControls}>
            <Pressable
              onPress={onPreviousAyah}
              disabled={!isCurrentSurahActive}
              style={[styles.ctrlBtn, !isCurrentSurahActive && styles.ctrlBtnDisabled]}>
              <SkipBack color={MobilePalette.text} size={20} />
            </Pressable>

            <Pressable onPress={handlePlayMain} style={styles.playMainBtn}>
              {isCurrentSurahActive && playback.isPlaying ? (
                <Pause color={MobilePalette.bg} size={24} fill={MobilePalette.bg} />
              ) : (
                <Play color={MobilePalette.bg} size={24} fill={MobilePalette.bg} />
              )}
            </Pressable>

            <Pressable
              onPress={onNextAyah}
              disabled={!isCurrentSurahActive}
              style={[styles.ctrlBtn, !isCurrentSurahActive && styles.ctrlBtnDisabled]}>
              <SkipForward color={MobilePalette.text} size={20} />
            </Pressable>

            <Pressable
              onPress={onStop}
              disabled={!isCurrentSurahActive}
              style={[styles.ctrlBtn, !isCurrentSurahActive && styles.ctrlBtnDisabled]}>
              <Square color={MobilePalette.dangerText} size={17} />
            </Pressable>
          </View>
        </View>
      </SafeAreaView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: MobilePalette.bg,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 16,
    paddingVertical: 12,
    borderBottomWidth: 1,
    borderBottomColor: MobilePalette.border,
    gap: 10,
  },
  iconBtn: {
    width: 36,
    height: 36,
    borderRadius: 18,
    backgroundColor: MobilePalette.surfaceRaised,
    alignItems: 'center',
    justifyContent: 'center',
  },
  headerCenter: {
    flex: 1,
  },
  headerTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.displaySemiBold,
    fontSize: 18,
  },
  headerSub: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 12,
    marginTop: 1,
  },
  pillAction: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 11,
    paddingVertical: 7,
    borderRadius: 20,
    backgroundColor: MobilePalette.surfaceRaised,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  pillActionActive: {
    backgroundColor: MobilePalette.gold,
    borderColor: MobilePalette.gold,
  },
  pillActionText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  pillActionTextActive: {
    color: MobilePalette.bg,
  },
  actionStrip: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    paddingHorizontal: 16,
    paddingVertical: 10,
    borderBottomWidth: 1,
    borderBottomColor: MobilePalette.border,
  },
  loopChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: MobilePalette.goldDeep,
    borderWidth: 1,
    borderColor: 'rgba(223, 197, 142, 0.3)',
  },
  loopChipText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  stripBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: MobilePalette.surface,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  stripBtnDone: {
    backgroundColor: MobilePalette.surfaceActive,
    borderColor: MobilePalette.borderActive,
  },
  stripBtnWatch: {
    backgroundColor: MobilePalette.goldDeep,
    borderColor: 'rgba(223, 197, 142, 0.38)',
  },
  stripBtnHifz: {
    backgroundColor: MobilePalette.surfaceActive,
    borderColor: MobilePalette.borderActive,
  },
  stripBtnText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  stripBtnTextDone: {
    color: MobilePalette.primarySoft,
  },
  stripBtnTextWatch: {
    color: MobilePalette.gold,
  },
  hifzDrawer: {
    backgroundColor: MobilePalette.surface,
    paddingHorizontal: 16,
    paddingVertical: 12,
    borderBottomWidth: 1,
    borderBottomColor: MobilePalette.border,
    gap: 10,
  },
  hifzRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  hifzLabel: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  hifzReset: {
    color: MobilePalette.primary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  rangeRow: {
    flexDirection: 'row',
    gap: 12,
  },
  stepperBox: {
    flex: 1,
    backgroundColor: MobilePalette.surfaceRaised,
    borderRadius: 12,
    paddingHorizontal: 12,
    paddingVertical: 8,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  stepperCaption: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  stepperControls: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  stepperBtn: {
    width: 28,
    height: 28,
    borderRadius: 14,
    backgroundColor: MobilePalette.bg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepperValue: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 15,
    minWidth: 26,
    textAlign: 'center',
  },
  chipRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  hifzChip: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: MobilePalette.surfaceRaised,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  hifzChipSelected: {
    backgroundColor: MobilePalette.primary,
    borderColor: MobilePalette.primary,
  },
  hifzChipText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 12,
  },
  hifzChipTextSelected: {
    color: MobilePalette.bg,
  },
  textContainer: {
    flex: 1,
  },
  centerState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 28,
    gap: 12,
  },
  stateText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 13,
    textAlign: 'center',
  },
  errorText: {
    color: MobilePalette.dangerText,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 14,
    textAlign: 'center',
  },
  ayahListContent: {
    paddingHorizontal: 16,
    paddingTop: 12,
    paddingBottom: 24,
    gap: 10,
  },
  basmalaBox: {
    alignItems: 'center',
    paddingVertical: 10,
    marginBottom: 4,
  },
  basmalaText: {
    color: MobilePalette.gold,
    fontSize: 22,
    lineHeight: 36,
    textAlign: 'center',
  },
  ayahCard: {
    backgroundColor: MobilePalette.surface,
    borderRadius: 16,
    padding: 14,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    gap: 8,
  },
  ayahCardActive: {
    backgroundColor: MobilePalette.surfaceActive,
    borderColor: MobilePalette.primary,
  },
  ayahCardDimmed: {
    opacity: 0.42,
  },
  ayahTopRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  ayahBadge: {
    minWidth: 28,
    height: 24,
    paddingHorizontal: 8,
    borderRadius: 12,
    backgroundColor: MobilePalette.surfaceRaised,
    alignItems: 'center',
    justifyContent: 'center',
  },
  ayahBadgeActive: {
    backgroundColor: MobilePalette.primary,
  },
  ayahBadgeText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 12,
  },
  ayahBadgeTextActive: {
    color: MobilePalette.bg,
  },
  playingTag: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11,
  },
  arabicText: {
    color: MobilePalette.text,
    fontSize: 23,
    lineHeight: 40,
    textAlign: 'right',
    writingDirection: 'rtl',
  },
  translitText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 13,
    lineHeight: 19,
  },
  frenchText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 13,
    lineHeight: 19,
  },
  maskedBox: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 18,
    borderRadius: 12,
    backgroundColor: MobilePalette.surfaceRaised,
  },
  maskedLabel: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  transportBar: {
    paddingHorizontal: 16,
    paddingTop: 12,
    paddingBottom: 14,
    backgroundColor: '#0A0D0C',
    borderTopWidth: 1,
    borderTopColor: MobilePalette.border,
    gap: 10,
  },
  transportMeta: {
    alignItems: 'center',
  },
  transportStatus: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
  transportSub: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
    marginTop: 2,
  },
  transportControls: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 16,
  },
  ctrlBtn: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: MobilePalette.surfaceRaised,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  ctrlBtnDisabled: {
    opacity: 0.35,
  },
  playMainBtn: {
    width: 58,
    height: 58,
    borderRadius: 29,
    backgroundColor: MobilePalette.primary,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
