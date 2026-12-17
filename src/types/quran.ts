export type ReciterId = 'husary' | 'alafasy' | 'minshawi' | 'sudais';

export type QuranPauseMode = 'none' | '3s' | '5s' | 'match';

export interface ReciterMeta {
  id: ReciterId;
  name: string;
  shortName: string;
  style: string;
  everyAyahFolder: string;
}

export interface SurahMeta {
  number: number;
  name: string; // French / transliterated name
  arabicName: string;
  frenchMeaning: string;
  ayahCount: number;
  revelationType: 'Mecquoise' | 'Médinoise';
}

export interface AyahContent {
  numberInSurah: number;
  arabic: string;
  transliteration: string;
  french: string;
}

export interface SurahTextBundle {
  surahNumber: number;
  hasBasmalaHeader: boolean;
  ayahs: AyahContent[];
  fetchedAt: number;
}

export interface QuranHifzConfig {
  fromAyah: number;
  toAyah: number;
  repeatPerAyah: number; // 1, 3, 5, 7, or 0 for infinite single-verse repeat
  pauseMode: QuranPauseMode;
}

export interface QuranPlaybackState {
  isActive: boolean;
  isPlaying: boolean;
  isBuffering: boolean;
  isPausedForRepeat: boolean;
  surahNumber: number;
  surahName: string;
  reciterId: ReciterId;
  currentAyah: number;
  totalAyahs: number;
  fromAyah: number;
  toAyah: number;
  repeatPerAyah: number;
  currentAyahRepeat: number;
  loopCount: number;
  pauseMode: QuranPauseMode;
  source: 'offline' | 'stream';
  error: string | null;
  updatedAt: number;
}

export interface CachedSurahEntry {
  reciterId: ReciterId;
  surahNumber: number;
  ayahCount: number;
  sizeBytes: number;
}

export const DEFAULT_QURAN_PLAYBACK_STATE: QuranPlaybackState = {
  isActive: false,
  isPlaying: false,
  isBuffering: false,
  isPausedForRepeat: false,
  surahNumber: 1,
  surahName: '',
  reciterId: 'husary',
  currentAyah: 1,
  totalAyahs: 7,
  fromAyah: 1,
  toAyah: 7,
  repeatPerAyah: 1,
  currentAyahRepeat: 1,
  loopCount: 1,
  pauseMode: 'none',
  source: 'stream',
  error: null,
  updatedAt: 0,
};
