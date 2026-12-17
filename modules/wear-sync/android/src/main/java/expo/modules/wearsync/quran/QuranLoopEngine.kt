package expo.modules.wearsync.quran

/**
 * Pure state machine governing forced-memorization Quran looping:
 * - Full-surah or [fromAyah..toAyah] infinite range loops
 * - Per-ayah repetition (1, 3, 5, 7, or 0 = infinite single-verse repeat)
 * - Optional repeat-after-me pause between verses
 */
class QuranLoopEngine(initialConfig: QuranPlaybackConfig) {

  sealed class CompletionStep {
    data class PauseThenAdvance(val delayMs: Long) : CompletionStep()
    data class PlayAyah(
      val ayahNumber: Int,
      val ayahRepeat: Int,
      val loopCount: Int
    ) : CompletionStep()
  }

  var config: QuranPlaybackConfig = initialConfig.normalized()
    private set

  var currentAyah: Int = config.startAyah
    private set

  var currentAyahRepeat: Int = 1
    private set

  var loopCount: Int = 1
    private set

  fun reset(newConfig: QuranPlaybackConfig) {
    config = newConfig.normalized()
    currentAyah = config.startAyah
    currentAyahRepeat = 1
    loopCount = 1
  }

  fun updateHifzOptions(
    fromAyah: Int,
    toAyah: Int,
    repeatPerAyah: Int,
    pauseMode: PauseMode
  ) {
    val updated = config.copy(
      fromAyah = fromAyah,
      toAyah = toAyah,
      startAyah = currentAyah,
      repeatPerAyah = repeatPerAyah,
      pauseMode = pauseMode
    ).normalized()
    config = updated
    if (currentAyah < config.fromAyah || currentAyah > config.toAyah) {
      currentAyah = config.fromAyah
      currentAyahRepeat = 1
    } else if (config.repeatPerAyah > 0 && currentAyahRepeat > config.repeatPerAyah) {
      currentAyahRepeat = config.repeatPerAyah
    }
  }

  fun computePauseDurationMs(lastAyahDurationMs: Long): Long {
    return when (config.pauseMode) {
      PauseMode.NONE -> 0L
      PauseMode.FIXED_3S -> 3_000L
      PauseMode.FIXED_5S -> 5_000L
      PauseMode.MATCH_AYAH -> {
        val base = if (lastAyahDurationMs > 0L) lastAyahDurationMs else 4_000L
        base.coerceIn(1_500L, 15_000L)
      }
    }
  }

  fun onAyahCompleted(lastAyahDurationMs: Long): CompletionStep {
    val pauseMs = computePauseDurationMs(lastAyahDurationMs)
    if (pauseMs > 0L) {
      return CompletionStep.PauseThenAdvance(pauseMs)
    }
    return advanceAfterAyah()
  }

  fun advanceAfterAyah(): CompletionStep.PlayAyah {
    if (config.repeatPerAyah == 0) {
      // Infinite single-verse repetition mode
      currentAyahRepeat += 1
      loopCount += 1
      return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
    }

    if (currentAyahRepeat < config.repeatPerAyah) {
      currentAyahRepeat += 1
      return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
    }

    // Move to next ayah in range, or wrap around to start of range (infinite loop)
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

  fun jumpToAyah(ayahNumber: Int): CompletionStep.PlayAyah {
    currentAyah = ayahNumber.coerceIn(config.fromAyah, config.toAyah)
    currentAyahRepeat = 1
    return CompletionStep.PlayAyah(currentAyah, currentAyahRepeat, loopCount)
  }
}
