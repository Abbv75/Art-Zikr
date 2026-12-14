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
}
