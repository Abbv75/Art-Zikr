package com.prayerwatch.app.zikr

import com.prayerwatch.app.data.ZikrItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZikrCycleLogicTest {

  @Test
  fun completesDefault333333CycleAndTriggersFinalCompletionScreen() {
    var state = ActiveZikrState(sessionActive = true)
    assertEquals(3, state.steps.size)
    assertEquals("SubhanAllah", state.zikrLabel)

    // Step 1: 33 SubhanAllah -> advances to Alhamdulillah, count resets to 0
    repeat(33) { idx ->
      state = state.withRecordedTap(fromSensor = true, nowMs = 1000L + idx).first
    }
    assertFalse(state.isCompleted)
    assertEquals(0, state.count)
    assertEquals(1, state.completedCycles)
    assertEquals(33, state.totalCount)
    assertEquals("Alhamdulillah", state.zikrLabel)

    // Step 2: 33 Alhamdulillah -> advances to Allahu Akbar, count resets to 0
    repeat(33) { idx ->
      state = state.withRecordedTap(fromSensor = false, nowMs = 2000L + idx).first
    }
    assertFalse(state.isCompleted)
    assertEquals(0, state.count)
    assertEquals(2, state.completedCycles)
    assertEquals(66, state.totalCount)
    assertEquals("Allahu Akbar", state.zikrLabel)

    // Step 3: 32 Allahu Akbar -> still in progress
    repeat(32) { idx ->
      state = state.withRecordedTap(fromSensor = true, nowMs = 3000L + idx).first
    }
    assertFalse(state.isCompleted)
    assertEquals(32, state.count)
    assertEquals(98, state.totalCount)

    // Final 33rd tap of step 3 -> completes full cycle (isCompleted = true, 3 green circles)
    val (finished, stepCompleted) = state.withRecordedTap(fromSensor = true, nowMs = 4000L)
    assertTrue(stepCompleted)
    assertTrue(finished.isCompleted)
    assertFalse(finished.sessionActive)
    assertEquals(3, finished.completedCycles)
    assertEquals(99, finished.totalCount)
  }

  @Test
  fun supportsCustomStepTargetsConfiguredFromMobile() {
    val customSteps = listOf(
      ZikrItem("subhanallah", "SubhanAllah", "سبحان الله", 10),
      ZikrItem("istighfar", "Astaghfirullah", "أستغفر الله", 20)
    )
    var state = ActiveZikrState(steps = customSteps, sessionActive = true)

    repeat(10) {
      state = state.withRecordedTap(fromSensor = false).first
    }
    assertFalse(state.isCompleted)
    assertEquals("Astaghfirullah", state.zikrLabel)
    assertEquals(1, state.completedCycles)
    assertEquals(10, state.totalCount)

    repeat(20) {
      state = state.withRecordedTap(fromSensor = false).first
    }
    assertTrue(state.isCompleted)
    assertEquals(2, state.completedCycles)
    assertEquals(30, state.totalCount)
  }
}
