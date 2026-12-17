package com.prayerwatch.app.quran

enum class WearPauseMode(val wireValue: String) {
  NONE("none"),
  FIXED_3S("3s"),
  FIXED_5S("5s"),
  MATCH_AYAH("match");

  companion object {
    fun fromWire(value: String?): WearPauseMode {
      return entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NONE
    }
  }
}

data class WearQuranConfig(
  val surahNumber: Int,
  val surahName: String,
  val totalAyahs: Int,
  val reciterId: String = WearQuranCatalog.DEFAULT_RECITER_ID,
  val fromAyah: Int = 1,
  val toAyah: Int = totalAyahs,
  val repeatPerAyah: Int = 1, // 0 = infinite single-verse repeat
  val pauseMode: WearPauseMode = WearPauseMode.NONE
) {
  fun normalized(): WearQuranConfig {
    val safeSurah = surahNumber.coerceIn(1, 114)
    val safeTotal = totalAyahs.coerceAtLeast(1)
    val safeFrom = fromAyah.coerceIn(1, safeTotal)
    val safeTo = toAyah.coerceIn(safeFrom, safeTotal)
    val safeRepeat = if (repeatPerAyah <= 0) 0 else repeatPerAyah.coerceAtMost(99)
    val safeReciter = WearQuranCatalog.resolveReciter(reciterId).id
    return copy(
      surahNumber = safeSurah,
      totalAyahs = safeTotal,
      reciterId = safeReciter,
      fromAyah = safeFrom,
      toAyah = safeTo,
      repeatPerAyah = safeRepeat
    )
  }
}

class WearQuranLoopEngine(initialConfig: WearQuranConfig) {

  sealed class CompletionStep {
    data class PauseThenAdvance(val delayMs: Long) : CompletionStep()
    data class PlayAyah(
      val ayahNumber: Int,
      val ayahRepeat: Int,
      val loopCount: Int
    ) : CompletionStep()
  }

  var config: WearQuranConfig = initialConfig.normalized()
    private set

  var currentAyah: Int = config.fromAyah
    private set

  var currentAyahRepeat: Int = 1
    private set

  var loopCount: Int = 1
    private set

  fun reset(newConfig: WearQuranConfig) {
    config = newConfig.normalized()
    currentAyah = config.fromAyah
    currentAyahRepeat = 1
    loopCount = 1
  }

  fun updateRepeatPerAyah(repeatPerAyah: Int) {
    val safe = if (repeatPerAyah <= 0) 0 else repeatPerAyah.coerceAtMost(99)
    config = config.copy(repeatPerAyah = safe)
    if (safe > 0 && currentAyahRepeat > safe) {
      currentAyahRepeat = safe
    }
  }

  fun computePauseDurationMs(lastAyahDurationMs: Long): Long {
    return when (config.pauseMode) {
      WearPauseMode.NONE -> 0L
      WearPauseMode.FIXED_3S -> 3_000L
      WearPauseMode.FIXED_5S -> 5_000L
      WearPauseMode.MATCH_AYAH -> {
        val base = if (lastAyahDurationMs > 0L) lastAyahDurationMs else 4_000L
        base.coerceIn(1_500L, 15_000L)
      }
    }
  }

  fun onAyahCompleted(lastAyahDurationMs: Long): CompletionStep {
    val pauseMs = computePauseDurationMs(lastAyahDurationMs)
    if (pauseMs > 0L) return CompletionStep.PauseThenAdvance(pauseMs)
    return advanceAfterAyah()
  }

  fun advanceAfterAyah(): CompletionStep.PlayAyah {
    if (config.repeatPerAyah == 0) {
      currentAyahRepeat += 1
      loopCount += 1
      return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
    }

    if (currentAyahRepeat < config.repeatPerAyah) {
      currentAyahRepeat += 1
      return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
    }

    currentAyahRepeat = 1
    if (currentAyah < config.toAyah) {
      currentAyah += 1
    } else {
      currentAyah = config.fromAyah
      loopCount += 1
    }
    return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
  }

  fun nextAyah(): CompletionStep.PlayAyah {
    currentAyahRepeat = 1
    if (currentAyah < config.toAyah) {
      currentAyah += 1
    } else {
      currentAyah = config.fromAyah
      loopCount += 1
    }
    return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
  }

  fun previousAyah(): CompletionStep.PlayAyah {
    currentAyahRepeat = 1
    if (currentAyah > config.fromAyah) {
      currentAyah -= 1
    } else {
      currentAyah = config.toAyah
    }
    return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
  }
}
