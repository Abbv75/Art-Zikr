import { RECITERS, SURAHS, getSurahMeta } from '../data/surahs';
import {
  buildAyahAudioUrl,
  sortSurahs,
  stripLeadingBasmala,
  toggleMemorizedInList,
} from '../services/quranService';

describe('Quran catalog & service helpers', () => {
  it('contains all 114 surahs with exact total of 6236 ayahs', () => {
    expect(SURAHS).toHaveLength(114);
    expect(SURAHS[0].number).toBe(1);
    expect(SURAHS[0].ayahCount).toBe(7);
    expect(SURAHS[113].number).toBe(114);
    expect(SURAHS[113].ayahCount).toBe(6);

    const totalAyahs = SURAHS.reduce((sum, s) => sum + s.ayahCount, 0);
    expect(totalAyahs).toBe(6236);
    expect(getSurahMeta(67)?.ayahCount).toBe(30);
    expect(getSurahMeta(112)?.ayahCount).toBe(4);
  });

  it('defines the 4 expected reciters', () => {
    expect(RECITERS.map((r) => r.id)).toEqual(['husary', 'alafasy', 'minshawi', 'sudais']);
  });

  it('builds valid EveryAyah zero-padded MP3 URLs', () => {
    expect(buildAyahAudioUrl('husary', 1, 1)).toBe(
      'https://everyayah.com/data/Husary_128kbps/001001.mp3'
    );
    expect(buildAyahAudioUrl('alafasy', 112, 4)).toBe(
      'https://everyayah.com/data/Alafasy_128kbps/112004.mp3'
    );
    expect(buildAyahAudioUrl('sudais', 67, 30)).toBe(
      'https://everyayah.com/data/Abdurrahmaan_As-Sudais_64kbps/067030.mp3'
    );
  });

  it('strips leading Basmala only for ayah 1 of surahs other than 1 and 9', () => {
    const rawIkhlas1 = 'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ قُلْ هُوَ ٱللَّهُ أَحَدٌ';
    expect(stripLeadingBasmala(rawIkhlas1, 112, 1)).toBe('قُلْ هُوَ ٱللَّهُ أَحَدٌ');

    // Surah 1 ayah 1 IS the Basmala — must be preserved
    const fatiha1 = 'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ';
    expect(stripLeadingBasmala(fatiha1, 1, 1)).toBe(fatiha1);

    // Ayah 2 is never stripped
    expect(stripLeadingBasmala('ٱللَّهُ ٱلصَّمَدُ', 112, 2)).toBe('ٱللَّهُ ٱلصَّمَدُ');
  });

  it('sorts surahs from shortest to longest when requested', () => {
    const shortest = sortSurahs(SURAHS, 'shortest');
    expect(shortest).toHaveLength(114);
    expect(shortest[0].ayahCount).toBe(3);
    expect(shortest[shortest.length - 1].number).toBe(2);
    expect(shortest[shortest.length - 1].ayahCount).toBe(286);

    const mushaf = sortSurahs(shortest, 'mushaf');
    expect(mushaf[0].number).toBe(1);
    expect(mushaf[113].number).toBe(114);
  });

  it('toggles memorized surahs in sorted order without duplicates', () => {
    let list = toggleMemorizedInList([], 112);
    list = toggleMemorizedInList(list, 1);
    list = toggleMemorizedInList(list, 114);
    expect(list).toEqual([1, 112, 114]);

    list = toggleMemorizedInList(list, 112);
    expect(list).toEqual([1, 114]);
  });
});
