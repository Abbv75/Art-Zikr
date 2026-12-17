import AsyncStorage from '@react-native-async-storage/async-storage';
import { getReciterMeta } from '../data/surahs';
import { AyahContent, QuranPauseMode, ReciterId, SurahMeta, SurahTextBundle } from '../types/quran';

export type SurahSortMode = 'mushaf' | 'shortest';

export function sortSurahs(surahs: SurahMeta[], mode: SurahSortMode): SurahMeta[] {
  if (mode === 'mushaf') {
    return [...surahs].sort((a, b) => a.number - b.number);
  }
  return [...surahs].sort((a, b) => a.ayahCount - b.ayahCount || b.number - a.number);
}

const TEXT_CACHE_PREFIX = '@prayerwatch/quran_text_v1_';
const PREFS_KEY = '@prayerwatch/quran_prefs_v1';

export interface QuranUserPrefs {
  reciterId: ReciterId;
  hideText: boolean;
  defaultRepeatPerAyah: number;
  defaultPauseMode: QuranPauseMode;
  memorizedSurahs: number[];
}

export const DEFAULT_QURAN_PREFS: QuranUserPrefs = {
  reciterId: 'husary',
  hideText: false,
  defaultRepeatPerAyah: 1,
  defaultPauseMode: 'none',
  memorizedSurahs: [],
};

export function toggleMemorizedInList(list: number[], surahNumber: number): number[] {
  const safe = Math.max(1, Math.min(114, Math.trunc(surahNumber)));
  if (list.includes(safe)) {
    return list.filter((n) => n !== safe);
  }
  return [...list, safe].sort((a, b) => a - b);
}

const BASMALA_PREFIXES = [
  'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ',
  'بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ',
  'بسم الله الرحمن الرحيم',
];

export const BASMALA_ARABIC = 'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ';

export function stripLeadingBasmala(arabicText: string, surahNumber: number, ayahNumber: number): string {
  if (ayahNumber !== 1 || surahNumber === 1 || surahNumber === 9) {
    return arabicText.trim();
  }
  const trimmed = arabicText.trim();
  for (const prefix of BASMALA_PREFIXES) {
    if (trimmed.startsWith(prefix)) {
      const rest = trimmed.slice(prefix.length).trim();
      if (rest.length > 0) return rest;
    }
  }
  return trimmed;
}

export function buildAyahAudioUrl(reciterId: ReciterId, surahNumber: number, ayahNumber: number): string {
  const reciter = getReciterMeta(reciterId);
  const sss = String(Math.max(1, Math.min(114, surahNumber))).padStart(3, '0');
  const aaa = String(Math.max(1, Math.min(286, ayahNumber))).padStart(3, '0');
  return `https://everyayah.com/data/${reciter.everyAyahFolder}/${sss}${aaa}.mp3`;
}

interface AlQuranEditionAyah {
  numberInSurah: number;
  text: string;
}

interface AlQuranEditionResponse {
  code: number;
  data: Array<{
    number: number;
    edition: { identifier: string };
    ayahs: AlQuranEditionAyah[];
  }>;
}

export async function fetchSurahText(surahNumber: number): Promise<SurahTextBundle> {
  const cacheKey = `${TEXT_CACHE_PREFIX}${surahNumber}`;
  try {
    const cached = await AsyncStorage.getItem(cacheKey);
    if (cached) {
      const parsed = JSON.parse(cached) as SurahTextBundle;
      if (Array.isArray(parsed.ayahs) && parsed.ayahs.length > 0) {
        return parsed;
      }
    }
  } catch {
    // Ignore corrupt cache and refetch
  }

  const url = `https://api.alquran.cloud/v1/surah/${surahNumber}/editions/quran-uthmani,en.transliteration,fr.hamidullah`;
  const response = await fetch(url);
  if (!response.ok) {
    throw new Error(`Impossible de charger le texte de la sourate (${response.status})`);
  }

  const payload = (await response.json()) as AlQuranEditionResponse;
  if (payload.code !== 200 || !Array.isArray(payload.data) || payload.data.length < 3) {
    throw new Error('Réponse invalide de l’API Coran');
  }

  const arabicEdition =
    payload.data.find((e) => e.edition.identifier === 'quran-uthmani') ?? payload.data[0];
  const translitEdition =
    payload.data.find((e) => e.edition.identifier === 'en.transliteration') ?? payload.data[1];
  const frenchEdition =
    payload.data.find((e) => e.edition.identifier === 'fr.hamidullah') ?? payload.data[2];

  const ayahs: AyahContent[] = arabicEdition.ayahs.map((arAyah, idx) => ({
    numberInSurah: arAyah.numberInSurah,
    arabic: stripLeadingBasmala(arAyah.text, surahNumber, arAyah.numberInSurah),
    transliteration: (translitEdition.ayahs[idx]?.text ?? '').trim(),
    french: (frenchEdition.ayahs[idx]?.text ?? '').trim(),
  }));

  const bundle: SurahTextBundle = {
    surahNumber,
    hasBasmalaHeader: surahNumber !== 1 && surahNumber !== 9,
    ayahs,
    fetchedAt: Date.now(),
  };

  try {
    await AsyncStorage.setItem(cacheKey, JSON.stringify(bundle));
  } catch {
    // Best-effort offline text cache
  }

  return bundle;
}

export async function loadQuranPrefs(): Promise<QuranUserPrefs> {
  try {
    const raw = await AsyncStorage.getItem(PREFS_KEY);
    if (!raw) return DEFAULT_QURAN_PREFS;
    const parsed = JSON.parse(raw) as Partial<QuranUserPrefs>;
    return {
      reciterId: parsed.reciterId ?? DEFAULT_QURAN_PREFS.reciterId,
      hideText: Boolean(parsed.hideText),
      defaultRepeatPerAyah:
        typeof parsed.defaultRepeatPerAyah === 'number'
          ? parsed.defaultRepeatPerAyah
          : DEFAULT_QURAN_PREFS.defaultRepeatPerAyah,
      defaultPauseMode: parsed.defaultPauseMode ?? DEFAULT_QURAN_PREFS.defaultPauseMode,
      memorizedSurahs: Array.isArray(parsed.memorizedSurahs)
        ? parsed.memorizedSurahs.filter((n): n is number => typeof n === 'number' && n >= 1 && n <= 114)
        : [],
    };
  } catch {
    return DEFAULT_QURAN_PREFS;
  }
}

export async function saveQuranPrefs(prefs: QuranUserPrefs): Promise<void> {
  try {
    await AsyncStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage errors
  }
}

export function formatBytesCompact(bytes: number): string {
  if (bytes < 1024) return `${bytes} o`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} Ko`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} Mo`;
}
