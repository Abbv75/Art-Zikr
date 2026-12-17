package com.prayerwatch.app.fasting

import com.prayerwatch.app.data.PrayerDaySchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FastingScheduleHelperTest {

  private val utc: TimeZone = TimeZone.getTimeZone("UTC")

  private fun epochUtc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
    return Calendar.getInstance(utc).apply {
      set(year, month - 1, day, hour, minute, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  @Test
  fun schedulesEvePromptForWeeklyPlannedDayAndSkipsConfirmedOrSkipped() {
    // 2026-12-17 is Thursday (ISO 4). Eve is 2026-12-16 at 21:00 UTC.
    val config = FastingConfigPayload(
      weeklyDays = listOf(4),
      evePromptTime = "21:00"
    )
    val now = epochUtc(2026, 12, 16, 15, 0)

    val prompt = FastingScheduleHelper.findNextEvePrompt(config, emptyMap(), now, tz = utc)
    assertNotNull(prompt)
    assertEquals("2026-12-17", prompt!!.targetDateIso)
    assertEquals(epochUtc(2026, 12, 16, 21, 0), prompt.triggerAtMs)

    // Once confirmed locally on the watch, prompt advances to next Thursday (2026-12-24)
    val nextPrompt = FastingScheduleHelper.findNextEvePrompt(
      config,
      mapOf("2026-12-17" to STATUS_CONFIRMED),
      now,
      tz = utc
    )
    assertNotNull(nextPrompt)
    assertEquals("2026-12-24", nextPrompt!!.targetDateIso)
  }

  @Test
  fun schedulesSuhoorFajrAndMaghribInOrderOnlyForConfirmedDays() {
    val fajrMs = epochUtc(2026, 12, 17, 6, 30)
    val maghribMs = epochUtc(2026, 12, 17, 17, 0)
    val day = PrayerDaySchedule(
      date = "2026-12-17",
      fajr = fajrMs,
      sunrise = fajrMs + 3600_000L,
      dhuhr = fajrMs + 6 * 3600_000L,
      asr = fajrMs + 8 * 3600_000L,
      maghrib = maghribMs,
      isha = maghribMs + 5400_000L,
      times = mapOf("Fajr" to "06:30", "Maghrib" to "17:00")
    )

    // Planned but NOT confirmed -> no fasting milestone armed yet
    val plannedCfg = FastingConfigPayload(weeklyDays = listOf(4), suhoorMinutesBeforeFajr = 30)
    assertNull(
      FastingScheduleHelper.findNextFastingMilestone(
        plannedCfg,
        listOf(day),
        emptyMap(),
        epochUtc(2026, 12, 16, 22, 0),
        utc
      )
    )

    // Confirmed -> 1) Suhoor at 06:00, 2) Fajr at 06:30, 3) Maghrib at 17:00
    val decisions = mapOf("2026-12-17" to STATUS_CONFIRMED)
    val m1 = FastingScheduleHelper.findNextFastingMilestone(
      plannedCfg, listOf(day), decisions, epochUtc(2026, 12, 16, 22, 0), utc
    )
    assertEquals(FastingMilestoneType.SUHOOR, m1?.type)
    assertEquals(epochUtc(2026, 12, 17, 6, 0), m1?.triggerAtMs)

    val m2 = FastingScheduleHelper.findNextFastingMilestone(
      plannedCfg, listOf(day), decisions, epochUtc(2026, 12, 17, 6, 1), utc
    )
    assertEquals(FastingMilestoneType.FAJR_START, m2?.type)
    assertEquals(fajrMs, m2?.triggerAtMs)

    val m3 = FastingScheduleHelper.findNextFastingMilestone(
      plannedCfg, listOf(day), decisions, epochUtc(2026, 12, 17, 6, 31), utc
    )
    assertEquals(FastingMilestoneType.MAGHRIB_IFTAR, m3?.type)
    assertEquals(maghribMs, m3?.triggerAtMs)
  }
}
