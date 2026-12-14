package com.prayerwatch.app.prayer

enum class SleepEvaluation {
  AWAKE,
  SLEEPING
}

/**
 * Pure Kotlin classifier determining whether the user is awake or still sleeping
 * at the post-prayer wake-up check deadline.
 *
 * Safety-first policy for prayer alarms: only suppress the alarm when clear wakefulness
 * evidence is observed (user confirmation, walking steps, or sustained wrist motion).
 */
object SleepMotionClassifier {

  fun evaluate(
    markedAwakeAfterPrayer: Boolean,
    stepsDeltaSincePrayer: Int?,
    activeAccelRatio: Float,
    meanLinearAccel: Float
  ): SleepEvaluation {
    if (markedAwakeAfterPrayer) return SleepEvaluation.AWAKE
    if (stepsDeltaSincePrayer != null && stepsDeltaSincePrayer >= 12) return SleepEvaluation.AWAKE
    if (activeAccelRatio >= 0.20f || meanLinearAccel >= 0.85f) return SleepEvaluation.AWAKE
    return SleepEvaluation.SLEEPING
  }
}
