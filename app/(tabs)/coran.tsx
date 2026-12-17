import React, { type ComponentRef, useMemo, useRef, useState } from 'react';
import {
  FlatList,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { BlurTargetView } from 'expo-blur';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  ArrowUpDown,
  Check,
  CheckCircle2,
  Download,
  Pause,
  Play,
  Repeat,
  Search,
  Square,
  Trash2,
  Watch,
  X,
} from 'lucide-react-native';
import { AmbientGlassBackdrop } from '@/src/components/AmbientGlassBackdrop';
import { AppHeader } from '@/src/components/AppHeader';
import { SurahPlayerSheet } from '@/src/components/quran/SurahPlayerSheet';
import { getSurahMeta, RECITERS, SURAHS } from '@/src/data/surahs';
import { useQuranPlayer } from '@/src/hooks/useQuranPlayer';
import { formatBytesCompact, sortSurahs, SurahSortMode } from '@/src/services/quranService';
import { MobileFonts, MobilePalette } from '@/src/theme/tokens';
import { SurahMeta } from '@/src/types/quran';

type FilterMode = 'all' | 'memorized' | 'offline' | 'watch';

export default function CoranScreen() {
  const backdropRef = useRef<ComponentRef<typeof View> | null>(null);
  const {
    prefs,
    playback,
    transfer,
    statusMessage,
    clearStatusMessage,
    setReciterId,
    toggleHideText,
    toggleMemorized,
    isMemorized,
    playSurahLoop,
    togglePlayPause,
    stop,
    nextAyah,
    previousAyah,
    jumpAyah,
    updateHifz,
    downloadSurah,
    deleteFromPhone,
    sendToWatch,
    isPhoneCached,
    isWatchCached,
    getPhoneCacheEntry,
  } = useQuranPlayer();

  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState<FilterMode>('all');
  const [sortMode, setSortMode] = useState<SurahSortMode>('mushaf');
  const [openedSurah, setOpenedSurah] = useState<SurahMeta | null>(null);

  const filteredSurahs = useMemo(() => {
    const q = search.trim().toLowerCase();
    const filtered = SURAHS.filter((s) => {
      if (filter === 'memorized' && !isMemorized(s.number)) return false;
      if (filter === 'offline' && !isPhoneCached(s.number)) return false;
      if (filter === 'watch' && !isWatchCached(s.number)) return false;
      if (!q) return true;
      return (
        String(s.number) === q ||
        s.name.toLowerCase().includes(q) ||
        s.frenchMeaning.toLowerCase().includes(q) ||
        s.arabicName.includes(q)
      );
    });
    return sortSurahs(filtered, sortMode);
  }, [search, filter, sortMode, isMemorized, isPhoneCached, isWatchCached]);

  const activeSurahMeta = playback.isActive ? getSurahMeta(playback.surahNumber) ?? null : null;
  const memorizedCount = prefs.memorizedSurahs.length;

  const handleOpenAndPlaySurah = (surah: SurahMeta) => {
    setOpenedSurah(surah);
    if (!playback.isActive || playback.surahNumber !== surah.number) {
      playSurahLoop(surah);
    }
  };

  return (
    <View style={styles.root}>
      <BlurTargetView ref={backdropRef} style={styles.backdropTarget}>
        <AmbientGlassBackdrop />
      </BlurTargetView>

      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <AppHeader
          title="Coran · Hifz"
          subtitle={`${memorizedCount} / 114 mémorisée${memorizedCount > 1 ? 's' : ''}`}
          blurTargetRef={backdropRef}
        />

        {/* Steady Single-Row Segmented Reciter Bar (no scroll stutter) */}
        <View style={styles.topControls}>
          <View style={styles.reciterSegmentBar}>
            {RECITERS.map((r) => {
              const active = prefs.reciterId === r.id;
              const compactLabel = r.shortName.replace('Al-', '').replace('As-', '');
              return (
                <Pressable
                  key={r.id}
                  onPress={() => setReciterId(r.id)}
                  style={[styles.reciterSegBtn, active && styles.reciterSegBtnActive]}>
                  <Text
                    style={[styles.reciterSegText, active && styles.reciterSegTextActive]}
                    numberOfLines={1}>
                    {compactLabel}
                  </Text>
                </Pressable>
              );
            })}
          </View>

          {/* Search Box */}
          <View style={styles.searchBox}>
            <Search color={MobilePalette.textMuted} size={15} />
            <TextInput
              value={search}
              onChangeText={setSearch}
              placeholder="Rechercher (Al-Mulk, 67, Ikhlas…)"
              placeholderTextColor={MobilePalette.textMuted}
              style={styles.searchInput}
              returnKeyType="search"
            />
            {search.length > 0 && (
              <Pressable onPress={() => setSearch('')} hitSlop={8}>
                <X color={MobilePalette.textMuted} size={15} />
              </Pressable>
            )}
          </View>

          {/* Filter & Sort Row */}
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.filterRow}>
            <Pressable
              onPress={() => setSortMode((m) => (m === 'mushaf' ? 'shortest' : 'mushaf'))}
              style={[
                styles.filterChip,
                styles.sortChip,
                sortMode === 'shortest' && styles.sortChipActive,
              ]}>
              <ArrowUpDown
                color={sortMode === 'shortest' ? MobilePalette.bg : MobilePalette.gold}
                size={12}
              />
              <Text
                style={[
                  styles.filterText,
                  styles.sortChipText,
                  sortMode === 'shortest' && styles.sortChipTextActive,
                ]}>
                {sortMode === 'shortest' ? 'Court → Long' : 'Par facilité'}
              </Text>
            </Pressable>

            {(
              [
                { id: 'all', label: 'Toutes' },
                { id: 'memorized', label: `Mémorisées (${memorizedCount})` },
                { id: 'offline', label: 'Hors-ligne' },
                { id: 'watch', label: 'Montre' },
              ] as const
            ).map((item) => {
              const selected = filter === item.id;
              return (
                <Pressable
                  key={item.id}
                  onPress={() => setFilter(item.id)}
                  style={[styles.filterChip, selected && styles.filterChipActive]}>
                  <Text style={[styles.filterText, selected && styles.filterTextActive]}>
                    {item.label}
                  </Text>
                </Pressable>
              );
            })}
          </ScrollView>
        </View>

        {/* Status Toast */}
        {statusMessage && (
          <Pressable onPress={clearStatusMessage} style={styles.statusBanner}>
            <Text style={styles.statusBannerText}>{statusMessage}</Text>
            <X color={MobilePalette.primarySoft} size={14} />
          </Pressable>
        )}

        {/* 114 Surahs List */}
        <FlatList
          data={filteredSurahs}
          keyExtractor={(item) => String(item.number)}
          contentContainerStyle={[
            styles.listContent,
            playback.isActive && activeSurahMeta ? { paddingBottom: 94 } : undefined,
          ]}
          initialNumToRender={16}
          maxToRenderPerBatch={20}
          windowSize={11}
          removeClippedSubviews
          ListEmptyComponent={
            <View style={styles.emptyBox}>
              <Text style={styles.emptyText}>Aucune sourate dans ce filtre.</Text>
            </View>
          }
          renderItem={({ item }) => {
            const isPlayingThis =
              playback.isActive && playback.surahNumber === item.number && playback.isPlaying;
            const isActiveThis = playback.isActive && playback.surahNumber === item.number;
            const memorized = isMemorized(item.number);
            const cachedPhone = isPhoneCached(item.number);
            const cachedWatch = isWatchCached(item.number);
            const cacheEntry = getPhoneCacheEntry(item.number);
            const isTransferring =
              transfer != null &&
              transfer.surahNumber === item.number &&
              transfer.reciterId === prefs.reciterId;

            return (
              <Pressable
                onPress={() => handleOpenAndPlaySurah(item)}
                style={[styles.surahCard, isActiveThis && styles.surahCardActive]}>
                <View
                  style={[
                    styles.numBadge,
                    memorized && styles.numBadgeMemorized,
                    isActiveThis && styles.numBadgeActive,
                  ]}>
                  <Text
                    style={[
                      styles.numText,
                      memorized && styles.numTextMemorized,
                      isActiveThis && styles.numTextActive,
                    ]}>
                    {item.number}
                  </Text>
                </View>

                <View style={styles.surahCenter}>
                  <View style={styles.surahTitleRow}>
                    <Text style={styles.surahName} numberOfLines={1}>
                      {item.name}
                    </Text>
                    <Text style={styles.surahArabic} numberOfLines={1}>
                      {item.arabicName}
                    </Text>
                  </View>
                  <Text style={styles.surahSub} numberOfLines={1}>
                    {item.frenchMeaning} · {item.ayahCount} v.
                    {memorized ? ' · Mémorisée ✓' : ''}
                    {cacheEntry ? ` · ${formatBytesCompact(cacheEntry.sizeBytes)}` : ''}
                  </Text>
                  {isTransferring && transfer && (
                    <Text style={styles.transferLabel}>
                      {transfer.kind === 'watch'
                        ? `Envoi montre… ${Math.round(transfer.progress * 100)}%`
                        : `Téléchargement… ${Math.round(transfer.progress * 100)}%`}
                    </Text>
                  )}
                </View>

                <View style={styles.surahActions}>
                  <Pressable
                    onPress={(e) => {
                      e.stopPropagation();
                      toggleMemorized(item.number);
                    }}
                    hitSlop={6}
                    style={[styles.smallActionBtn, memorized && styles.smallActionCached]}>
                    <CheckCircle2
                      color={memorized ? MobilePalette.primary : MobilePalette.textMuted}
                      size={14}
                    />
                  </Pressable>

                  <Pressable
                    onPress={(e) => {
                      e.stopPropagation();
                      if (cachedPhone) {
                        deleteFromPhone(item);
                      } else {
                        downloadSurah(item);
                      }
                    }}
                    hitSlop={6}
                    style={[styles.smallActionBtn, cachedPhone && styles.smallActionCached]}>
                    {cachedPhone ? (
                      <Trash2 color={MobilePalette.primary} size={14} />
                    ) : (
                      <Download color={MobilePalette.textSecondary} size={14} />
                    )}
                  </Pressable>

                  <Pressable
                    onPress={(e) => {
                      e.stopPropagation();
                      sendToWatch(item);
                    }}
                    hitSlop={6}
                    style={[styles.smallActionBtn, cachedWatch && styles.smallActionWatch]}>
                    {cachedWatch ? (
                      <Check color={MobilePalette.gold} size={14} />
                    ) : (
                      <Watch color={MobilePalette.textSecondary} size={14} />
                    )}
                  </Pressable>

                  <Pressable
                    onPress={(e) => {
                      e.stopPropagation();
                      if (isActiveThis) {
                        togglePlayPause();
                      } else {
                        playSurahLoop(item);
                      }
                    }}
                    hitSlop={6}
                    style={[styles.playIconBtn, isActiveThis && styles.playIconBtnActive]}>
                    {isPlayingThis ? (
                      <Pause color={MobilePalette.bg} size={14} fill={MobilePalette.bg} />
                    ) : (
                      <Play
                        color={isActiveThis ? MobilePalette.bg : MobilePalette.primary}
                        size={14}
                        fill={isActiveThis ? MobilePalette.bg : MobilePalette.primary}
                      />
                    )}
                  </Pressable>
                </View>
              </Pressable>
            );
          }}
        />

        {/* Sleek Bottom-Docked Mini-Player (Spotify/Apple Music style above tab bar) */}
        {playback.isActive && activeSurahMeta && (
          <Pressable
            onPress={() => setOpenedSurah(activeSurahMeta)}
            style={styles.bottomDockWrap}>
            <View style={styles.bottomDockCard}>
              <View style={styles.miniLeft}>
                <View style={styles.miniLoopBadge}>
                  <Repeat color={MobilePalette.gold} size={12} />
                  <Text style={styles.miniLoopText}>#{playback.loopCount}</Text>
                </View>
                <View style={styles.miniMeta}>
                  <Text style={styles.miniTitle} numberOfLines={1}>
                    {activeSurahMeta.number}. {activeSurahMeta.name}
                  </Text>
                  <Text style={styles.miniSub} numberOfLines={1}>
                    Verset {playback.currentAyah}/{activeSurahMeta.ayahCount}
                    {playback.repeatPerAyah === 0
                      ? ' · Rép. ∞'
                      : playback.repeatPerAyah > 1
                        ? ` · Rép. ${playback.currentAyahRepeat}/${playback.repeatPerAyah}`
                        : ''}
                    {' · '}Ouvrir texte
                  </Text>
                </View>
              </View>

              <View style={styles.dockActions}>
                <Pressable
                  onPress={(e) => {
                    e.stopPropagation();
                    togglePlayPause();
                  }}
                  style={styles.miniPlayBtn}>
                  {playback.isPlaying ? (
                    <Pause color={MobilePalette.bg} size={17} fill={MobilePalette.bg} />
                  ) : (
                    <Play color={MobilePalette.bg} size={17} fill={MobilePalette.bg} />
                  )}
                </Pressable>

                <Pressable
                  onPress={(e) => {
                    e.stopPropagation();
                    stop();
                  }}
                  style={styles.miniStopBtn}
                  hitSlop={6}>
                  <Square color={MobilePalette.dangerText} size={13} />
                </Pressable>
              </View>
            </View>
          </Pressable>
        )}
      </SafeAreaView>

      <SurahPlayerSheet
        visible={openedSurah !== null}
        surah={openedSurah}
        reciterId={prefs.reciterId}
        playback={playback}
        hideText={prefs.hideText}
        isMemorized={openedSurah ? isMemorized(openedSurah.number) : false}
        isPhoneCached={openedSurah ? isPhoneCached(openedSurah.number) : false}
        isWatchCached={openedSurah ? isWatchCached(openedSurah.number) : false}
        transfer={transfer}
        onClose={() => setOpenedSurah(null)}
        onToggleHideText={toggleHideText}
        onToggleMemorized={toggleMemorized}
        onPlaySurah={playSurahLoop}
        onTogglePlayPause={togglePlayPause}
        onNextAyah={nextAyah}
        onPreviousAyah={previousAyah}
        onJumpAyah={jumpAyah}
        onStop={stop}
        onUpdateHifz={updateHifz}
        onDownloadSurah={downloadSurah}
        onSendToWatch={sendToWatch}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: MobilePalette.bg,
  },
  backdropTarget: {
    ...StyleSheet.absoluteFill,
  },
  safeArea: {
    flex: 1,
  },
  topControls: {
    paddingHorizontal: 18,
    paddingTop: 6,
    paddingBottom: 10,
    gap: 8,
  },
  reciterSegmentBar: {
    flexDirection: 'row',
    backgroundColor: MobilePalette.surface,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    padding: 3,
    gap: 3,
  },
  reciterSegBtn: {
    flex: 1,
    height: 32,
    borderRadius: 9,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 4,
  },
  reciterSegBtnActive: {
    backgroundColor: MobilePalette.surfaceActive,
    borderWidth: 1,
    borderColor: MobilePalette.borderActive,
  },
  reciterSegText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  reciterSegTextActive: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyBold,
  },
  searchBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    backgroundColor: MobilePalette.surface,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    paddingHorizontal: 12,
    height: 40,
  },
  searchInput: {
    flex: 1,
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 13,
  },
  filterRow: {
    flexDirection: 'row',
    gap: 7,
  },
  filterChip: {
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: MobilePalette.surface,
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  filterChipActive: {
    backgroundColor: MobilePalette.primary,
    borderColor: MobilePalette.primary,
  },
  filterText: {
    color: MobilePalette.textSecondary,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11,
  },
  filterTextActive: {
    color: MobilePalette.bg,
  },
  sortChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    backgroundColor: MobilePalette.goldDeep,
    borderColor: 'rgba(223, 197, 142, 0.4)',
  },
  sortChipActive: {
    backgroundColor: MobilePalette.gold,
    borderColor: MobilePalette.gold,
  },
  sortChipText: {
    color: MobilePalette.gold,
  },
  sortChipTextActive: {
    color: MobilePalette.bg,
  },
  statusBanner: {
    marginHorizontal: 18,
    marginBottom: 8,
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: 12,
    backgroundColor: MobilePalette.surfaceActive,
    borderWidth: 1,
    borderColor: MobilePalette.borderActive,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  statusBannerText: {
    flex: 1,
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 12,
  },
  listContent: {
    paddingHorizontal: 18,
    paddingBottom: 26,
    gap: 8,
  },
  emptyBox: {
    paddingVertical: 40,
    alignItems: 'center',
  },
  emptyText: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyMedium,
    fontSize: 13,
  },
  surahCard: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: MobilePalette.surface,
    borderRadius: 16,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    paddingHorizontal: 11,
    paddingVertical: 11,
    gap: 9,
  },
  surahCardActive: {
    backgroundColor: MobilePalette.surfaceActive,
    borderColor: MobilePalette.borderActive,
  },
  numBadge: {
    width: 31,
    height: 31,
    borderRadius: 10,
    backgroundColor: MobilePalette.surfaceRaised,
    alignItems: 'center',
    justifyContent: 'center',
  },
  numBadgeMemorized: {
    backgroundColor: 'rgba(92, 196, 154, 0.16)',
    borderWidth: 1,
    borderColor: 'rgba(92, 196, 154, 0.4)',
  },
  numBadgeActive: {
    backgroundColor: MobilePalette.primary,
    borderWidth: 0,
  },
  numText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 12,
  },
  numTextMemorized: {
    color: MobilePalette.primarySoft,
  },
  numTextActive: {
    color: MobilePalette.bg,
  },
  surahCenter: {
    flex: 1,
  },
  surahTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 6,
  },
  surahName: {
    flex: 1,
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 14,
  },
  surahArabic: {
    color: MobilePalette.gold,
    fontSize: 14,
  },
  surahSub: {
    color: MobilePalette.textMuted,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
    marginTop: 2,
  },
  transferLabel: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 11,
    marginTop: 3,
  },
  surahActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  smallActionBtn: {
    width: 28,
    height: 28,
    borderRadius: 14,
    backgroundColor: MobilePalette.surfaceRaised,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: MobilePalette.border,
  },
  smallActionCached: {
    borderColor: MobilePalette.borderActive,
    backgroundColor: MobilePalette.surfaceActive,
  },
  smallActionWatch: {
    borderColor: 'rgba(223, 197, 142, 0.45)',
    backgroundColor: MobilePalette.goldDeep,
  },
  playIconBtn: {
    width: 30,
    height: 30,
    borderRadius: 15,
    backgroundColor: MobilePalette.surfaceActive,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: MobilePalette.borderActive,
  },
  playIconBtnActive: {
    backgroundColor: MobilePalette.primary,
    borderColor: MobilePalette.primary,
  },
  bottomDockWrap: {
    position: 'absolute',
    left: 14,
    right: 14,
    bottom: 10,
  },
  bottomDockCard: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 18,
    backgroundColor: '#101D18',
    borderWidth: 1,
    borderColor: MobilePalette.borderActive,
    gap: 10,
    elevation: 8,
  },
  miniLeft: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  miniLoopBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 8,
    paddingVertical: 5,
    borderRadius: 12,
    backgroundColor: MobilePalette.goldDeep,
  },
  miniLoopText: {
    color: MobilePalette.gold,
    fontFamily: MobileFonts.bodyBold,
    fontSize: 11,
  },
  miniMeta: {
    flex: 1,
  },
  miniTitle: {
    color: MobilePalette.text,
    fontFamily: MobileFonts.bodySemiBold,
    fontSize: 13,
  },
  miniSub: {
    color: MobilePalette.primarySoft,
    fontFamily: MobileFonts.bodyRegular,
    fontSize: 11,
    marginTop: 1,
  },
  dockActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  miniPlayBtn: {
    width: 36,
    height: 36,
    borderRadius: 18,
    backgroundColor: MobilePalette.primary,
    alignItems: 'center',
    justifyContent: 'center',
  },
  miniStopBtn: {
    width: 32,
    height: 32,
    borderRadius: 16,
    backgroundColor: MobilePalette.surfaceRaised,
    borderWidth: 1,
    borderColor: MobilePalette.border,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
