package com.prayerwatch.app.quran

import org.junit.Assert.assertEquals
import org.junit.Test

class WearQuranLoopEngineTest {

  @Test
  fun catalogContainsAll114SurahsAnd6236Ayahs() {
    assertEquals(114, WearQuranCatalog.SURAHS.size)
    assertEquals(6236, WearQuranCatalog.SURAHS.sumOf { it.ayahCount })
    assertEquals("Al-Ikhlaas", WearQuranCatalog.findSurah(112).name)
    assertEquals(4, WearQuranCatalog.findSurah(112).ayahCount)

    val byShortest = WearQuranCatalog.sortedSurahs(byShortest = true)
    assertEquals(3, byShortest.first().ayahCount)
    assertEquals(286, byShortest.last().ayahCount)
    assertEquals(2, byShortest.last().number)
  }

  @Test
  fun fullSurahInfiniteLoopWrapsAndIncrementsCounter() {
    val engine = WearQuranLoopEngine(
      WearQuranConfig(
        surahNumber = 112,
        surahName = "Al-Ikhlaas",
        totalAyahs = 4,
        repeatPerAyah = 1
      )
    )
    assertEquals(1, engine.currentAyah)
    assertEquals(2, engine.advanceAfterAyah().ayahNumber)
    assertEquals(3, engine.advanceAfterAyah().ayahNumber)
    assertEquals(4, engine.advanceAfterAyah().ayahNumber)
    val wrap = engine.advanceAfterAyah()
    assertEquals(1, wrap.ayahNumber)
    assertEquals(2, wrap.loopCount)
  }

  @Test
  fun perAyahRepeatAndInfiniteRepeatWorkAsExpected() {
    val engine = WearQuranLoopEngine(
      WearQuranConfig(
        surahNumber = 112,
        surahName = "Al-Ikhlaas",
        totalAyahs = 4,
        repeatPerAyah = 3
      )
    )
    assertEquals(1, engine.advanceAfterAyah().ayahNumber) // rep 2
    assertEquals(1, engine.advanceAfterAyah().ayahNumber) // rep 3
    assertEquals(2, engine.advanceAfterAyah().ayahNumber) // next ayah

    engine.updateRepeatPerAyah(0) // infinite single verse
    val inf1 = engine.advanceAfterAyah()
    assertEquals(2, inf1.ayahNumber)
    assertEquals(2, inf1.loopCount)
  }
}
