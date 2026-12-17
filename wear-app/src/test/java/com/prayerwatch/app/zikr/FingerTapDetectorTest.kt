package com.prayerwatch.app.zikr

import com.prayerwatch.app.data.TapSensitivity
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sin

class FingerTapDetectorTest {

  @Test
  fun detectsCrispFingerTapImpulse() {
    val processor = FingerTapSignalProcessor(TapSensitivity.MEDIUM)
    var detections = 0

    for (t in 0L..100L step 10L) {
      if (processor.onSample(0.08f, 0.05f, 0.0f, t)) detections++
    }
    if (processor.onSample(0.65f, 0.2f, 0.1f, 110L)) detections++
    if (processor.onSample(0.58f, 0.1f, 0.1f, 120L)) detections++
    if (processor.onSample(0.15f, 0.05f, 0.0f, 130L)) detections++

    assertEquals(1, detections)
  }

  @Test
  fun detectsVeryLightTapOnHighSensitivityAndIgnoresRestJitter() {
    val processor = FingerTapSignalProcessor(TapSensitivity.HIGH)
    var detections = 0

    for (t in 0L..100L step 10L) {
      if (processor.onSample(0.12f, 0.08f, 0.05f, t)) detections++
    }
    assertEquals(0, detections)

    if (processor.onSample(0.38f, 0.1f, 0.05f, 120L)) detections++
    if (processor.onSample(0.10f, 0.05f, 0.0f, 140L)) detections++

    assertEquals(1, detections)
  }

  @Test
  fun debouncesRapidDoubleBounceWithinWindow() {
    val processor = FingerTapSignalProcessor(TapSensitivity.MEDIUM, debounceMs = 350L)
    var detections = 0

    if (processor.onSample(3.5f, 0f, 0f, 100L)) detections++
    if (processor.onSample(0.2f, 0f, 0f, 140L)) detections++

    if (processor.onSample(3.5f, 0f, 0f, 200L)) detections++
    if (processor.onSample(0.2f, 0f, 0f, 240L)) detections++

    if (processor.onSample(3.5f, 0f, 0f, 520L)) detections++
    if (processor.onSample(0.2f, 0f, 0f, 560L)) detections++

    assertEquals(2, detections)
  }

  @Test
  fun suppressesHapticOrTouchReboundDuringBlankingWindow() {
    val processor = FingerTapSignalProcessor(TapSensitivity.HIGH)
    var detections = 0

    processor.suppressFor(550L)
    // Simulated haptic/touch vibrations at 100ms, 220ms, 400ms must be ignored
    for (t in listOf(100L, 220L, 400L)) {
      if (processor.onSample(2.5f, 1.5f, 1.0f, t)) detections++
      if (processor.onSample(0.05f, 0.05f, 0.05f, t + 20L)) detections++
    }
    assertEquals(0, detections)

    // Real tap after blanking expires (> 100 + 550 = 650ms) succeeds
    if (processor.onSample(0.8f, 0.1f, 0.05f, 700L)) detections++
    if (processor.onSample(0.05f, 0.05f, 0.05f, 720L)) detections++
    assertEquals(1, detections)
  }

  @Test
  fun rejectsSustainedWalkingOrArmSwing() {
    val processor = FingerTapSignalProcessor(TapSensitivity.MEDIUM)
    var detections = 0

    for (t in 0L..2000L step 20L) {
      val swing = 4.0f * sin(t / 140.0).toFloat()
      if (processor.onSample(swing, 0.5f, 0.2f, t)) {
        detections++
      }
    }

    assertEquals(0, detections)
  }

  @Test
  fun continuousSensitivityInterpolatesMonotonically() {
    val firm = FingerTapSignalProcessor.thresholdFor(1)
    val low = FingerTapSignalProcessor.thresholdFor(25)
    val medium = FingerTapSignalProcessor.thresholdFor(60)
    val high = FingerTapSignalProcessor.thresholdFor(90)
    val ultra = FingerTapSignalProcessor.thresholdFor(100)

    assert(firm > low && low > medium && medium > high && high > ultra)
    assertEquals(0.95f, low, 0.001f)
    assertEquals(0.55f, medium, 0.001f)
    assertEquals(0.32f, high, 0.001f)
  }

  @Test
  fun detectsDoubleAndTripleTapGesturesAndResetsOnTimeout() {
    val tracker = MultiTapGestureTracker(maxGapMs = 700L)

    // Double tap: 1st tap returns false, 2nd within 400ms returns true
    assertEquals(false, tracker.registerTap(1000L, requiredTaps = 2))
    assertEquals(true, tracker.registerTap(1400L, requiredTaps = 2))

    // Timeout breaks streak
    assertEquals(false, tracker.registerTap(2000L, requiredTaps = 2))
    assertEquals(false, tracker.registerTap(2900L, requiredTaps = 2))
    assertEquals(true, tracker.registerTap(3200L, requiredTaps = 2))

    // Triple tap: 1st -> false, 2nd -> false, 3rd within window -> true
    assertEquals(false, tracker.registerTap(5000L, requiredTaps = 3))
    assertEquals(false, tracker.registerTap(5300L, requiredTaps = 3))
    assertEquals(true, tracker.registerTap(5650L, requiredTaps = 3))
  }

  @Test
  fun rejectsWristRotationAndPostTurnDecelerationSpike() {
    val processor = FingerTapSignalProcessor(TapSensitivity.HIGH)
    var detections = 0

    // Wrist raise/twist (2.8 rad/s) + linear accel spike at end of turn
    processor.onGyroSample(2.6f, 0.9f, 0.3f, 100L)
    if (processor.onSample(1.1f, 0.4f, 0.2f, 110L)) detections++
    if (processor.onSample(0.1f, 0.05f, 0.0f, 130L)) detections++

    // Abrupt wrist stop 150ms later (still within 280ms gyro veto cooldown) -> rejected
    processor.onGyroSample(0.2f, 0.1f, 0.05f, 250L)
    if (processor.onSample(0.9f, 0.2f, 0.1f, 260L)) detections++
    if (processor.onSample(0.08f, 0.04f, 0.0f, 280L)) detections++
    assertEquals(0, detections)

    // Calm wrist 450ms later + real finger tap with slight micro-tremor (0.35 rad/s) -> accepted
    processor.onGyroSample(0.30f, 0.15f, 0.05f, 650L)
    if (processor.onSample(0.05f, 0.05f, 0.0f, 660L)) detections++
    if (processor.onSample(0.55f, 0.12f, 0.05f, 670L)) detections++
    if (processor.onSample(0.06f, 0.04f, 0.0f, 690L)) detections++
    assertEquals(1, detections)
  }

  @Test
  fun rejectsSlowGradualArmLiftAndViolentShake() {
    val processor = FingerTapSignalProcessor(TapSensitivity.MEDIUM)
    var detections = 0

    // Slow gradual lift (max sample-to-sample rise 0.14 < 0.42 * 0.55 = 0.231) -> rejected
    val ramp = listOf(0.10f, 0.24f, 0.38f, 0.50f, 0.62f, 0.48f, 0.34f, 0.15f)
    ramp.forEachIndexed { i, v ->
      if (processor.onSample(v, 0f, 0f, 100L + i * 10L)) detections++
    }
    assertEquals(0, detections)

    // Violent arm shake/slam (> 9.5 m/s^2 ceiling) -> rejected
    if (processor.onSample(0.05f, 0f, 0f, 800L)) detections++
    if (processor.onSample(12.0f, 1.0f, 0.5f, 810L)) detections++
    if (processor.onSample(0.08f, 0f, 0f, 830L)) detections++
    assertEquals(0, detections)
  }
}
