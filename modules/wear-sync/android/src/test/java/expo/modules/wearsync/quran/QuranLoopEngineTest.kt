package expo.modules.wearsync.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranLoopEngineTest {

  @Test
  fun fullSurahInfiniteLoopIncrementsLoopCountOnWrap() {
    val engine = QuranLoopEngine(
      QuranPlaybackConfig(
        surahNumber = 112,
        surahName = "Al-Ikhlas",
        totalAyahs = 4
      )
    )

    assertEquals(1, engine.currentAyah)
    assertEquals(1, engine.loopCount)

    val s2 = engine.onAyahCompleted(3000L) as QuranLoopEngine.CompletionStep.PlayAyah
    assertEquals(2, s2.ayahNumber)
    assertEquals(1, s2.loopCount)

    val s3 = engine.onAyahCompleted(3000L) as QuranLoopEngine.CompletionStep.PlayAyah
    assertEquals(3, s3.ayahNumber)

    val s4 = engine.onAyahCompleted(3000L) as QuranLoopEngine.CompletionStep.PlayAyah
    assertEquals(4, s4.ayahNumber)

    val wrap = engine.onAyahCompleted(3000L) as QuranLoopEngine.CompletionStep.PlayAyah
    assertEquals(1, wrap.ayahNumber)
    assertEquals(2, wrap.loopCount)
  }

  @Test
  fun hifzRangeWithPerAyahRepeatCyclesCorrectly() {
    val engine = QuranLoopEngine(
      QuranPlaybackConfig(
        surahNumber = 67,
        surahName = "Al-Mulk",
        totalAyahs = 30,
        fromAyah = 2,
        toAyah = 3,
        repeatPerAyah = 3
      )
    )

    assertEquals(2, engine.currentAyah)
    assertEquals(1, engine.currentAyahRepeat)

    val r2 = engine.advanceAfterAyah()
    assertEquals(2, r2.ayahNumber)
    assertEquals(2, r2.ayahRepeat)
    assertEquals(1, r2.loopCount)

    val r3 = engine.advanceAfterAyah()
    assertEquals(2, r3.ayahNumber)
    assertEquals(3, r3.ayahRepeat)

    val nextAyah = engine.advanceAfterAyah()
    assertEquals(3, nextAyah.ayahNumber)
    assertEquals(1, nextAyah.ayahRepeat)
    assertEquals(1, nextAyah.loopCount)

    engine.advanceAfterAyah() // ayah 3 rep 2
    engine.advanceAfterAyah() // ayah 3 rep 3

    val wrapped = engine.advanceAfterAyah()
    assertEquals(2, wrapped.ayahNumber)
    assertEquals(1, wrapped.ayahRepeat)
    assertEquals(2, wrapped.loopCount)
  }

  @Test
  fun infiniteSingleVerseRepeatStaysOnSameAyah() {
    val engine = QuranLoopEngine(
      QuranPlaybackConfig(
        surahNumber = 2,
        surahName = "Al-Baqara",
        totalAyahs = 286,
        fromAyah = 255,
        toAyah = 255,
        repeatPerAyah = 0 // infinite
      )
    )

    val step1 = engine.advanceAfterAyah()
    assertEquals(255, step1.ayahNumber)
    assertEquals(2, step1.ayahRepeat)
    assertEquals(2, step1.loopCount)

    val step2 = engine.advanceAfterAyah()
    assertEquals(255, step2.ayahNumber)
    assertEquals(3, step2.ayahRepeat)
    assertEquals(3, step2.loopCount)
  }

  @Test
  fun pauseModesReturnExpectedDelays() {
    val fixed3 = QuranLoopEngine(
      QuranPlaybackConfig(112, "Al-Ikhlas", 4, pauseMode = PauseMode.FIXED_3S)
    )
    val step3 = fixed3.onAyahCompleted(2000L)
    assertTrue(step3 is QuranLoopEngine.CompletionStep.PauseThenAdvance)
    assertEquals(3000L, (step3 as QuranLoopEngine.CompletionStep.PauseThenAdvance).delayMs)

    val match = QuranLoopEngine(
      QuranPlaybackConfig(112, "Al-Ikhlas", 4, pauseMode = PauseMode.MATCH_AYAH)
    )
    assertEquals(1500L, match.computePauseDurationMs(800L))
    assertEquals(6200L, match.computePauseDurationMs(6200L))
    assertEquals(15000L, match.computePauseDurationMs(40000L))
  }

  @Test
  fun manualNextAndPreviousRespectRangeBounds() {
    val engine = QuranLoopEngine(
      QuranPlaybackConfig(1, "Al-Fatiha", 7, fromAyah = 2, toAyah = 4, repeatPerAyah = 3)
    )

    val prevWrap = engine.previousAyah()
    assertEquals(4, prevWrap.ayahNumber)
    assertEquals(1, prevWrap.ayahRepeat)

    val nextWrap = engine.nextAyah()
    assertEquals(2, nextWrap.ayahNumber)
    assertEquals(2, nextWrap.loopCount)
  }

  @Test
  fun buildsExpectedEveryAyahUrls() {
    assertEquals(
      "https://everyayah.com/data/Husary_128kbps/001001.mp3",
      QuranReciters.buildAyahAudioUrl("husary", 1, 1)
    )
    assertEquals(
      "https://everyayah.com/data/Alafasy_128kbps/112004.mp3",
      QuranReciters.buildAyahAudioUrl("alafasy", 112, 4)
    )
    assertEquals(
      "https://everyayah.com/data/Abdurrahmaan_As-Sudais_64kbps/067030.mp3",
      QuranReciters.buildAyahAudioUrl("sudais", 67, 30)
    )
  }
}
