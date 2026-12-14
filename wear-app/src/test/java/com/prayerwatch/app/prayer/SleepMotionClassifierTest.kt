package com.prayerwatch.app.prayer

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepMotionClassifierTest {

  @Test
  fun triggersWakeAlarmWhenStillAndZeroSteps() {
    val result = SleepMotionClassifier.evaluate(
      markedAwakeAfterPrayer = false,
      stepsDeltaSincePrayer = 0,
      activeAccelRatio = 0.02f,
      meanLinearAccel = 0.08f
    )
    assertEquals(SleepEvaluation.SLEEPING, result)
  }

  @Test
  fun suppressesAlarmWhenUserWalkedEnoughSteps() {
    val result = SleepMotionClassifier.evaluate(
      markedAwakeAfterPrayer = false,
      stepsDeltaSincePrayer = 15,
      activeAccelRatio = 0.01f,
      meanLinearAccel = 0.05f
    )
    assertEquals(SleepEvaluation.AWAKE, result)
  }

  @Test
  fun suppressesAlarmOnSustainedWristMotionOrConfirmation() {
    val byMotion = SleepMotionClassifier.evaluate(
      markedAwakeAfterPrayer = false,
      stepsDeltaSincePrayer = null,
      activeAccelRatio = 0.35f,
      meanLinearAccel = 1.1f
    )
    assertEquals(SleepEvaluation.AWAKE, byMotion)

    val byConfirm = SleepMotionClassifier.evaluate(
      markedAwakeAfterPrayer = true,
      stepsDeltaSincePrayer = 0,
      activeAccelRatio = 0f,
      meanLinearAccel = 0f
    )
    assertEquals(SleepEvaluation.AWAKE, byConfirm)
  }
}
