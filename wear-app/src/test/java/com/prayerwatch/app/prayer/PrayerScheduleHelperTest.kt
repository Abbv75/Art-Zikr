package com.prayerwatch.app.prayer

import com.prayerwatch.app.data.PrayerDaySchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PrayerScheduleHelperTest {

  private val day1 = PrayerDaySchedule(
    date = "2026-12-14",
    fajr = 1_000L,
    sunrise = 2_000L,
    dhuhr = 3_000L,
    asr = 4_000L,
    maghrib = 5_000L,
    isha = 6_000L,
    times = mapOf(
      "Fajr" to "06:48",
      "Sunrise" to "08:36",
      "Dhuhr" to "12:46",
      "Asr" to "14:43",
      "Maghrib" to "16:56",
      "Isha" to "18:36"
    )
  )

  private val day2 = PrayerDaySchedule(
    date = "2026-12-15",
    fajr = 10_000L,
    sunrise = 11_000L,
    dhuhr = 12_000L,
    asr = 13_000L,
    maghrib = 14_000L,
    isha = 15_000L,
    times = mapOf(
      "Fajr" to "06:49",
      "Sunrise" to "08:37",
      "Dhuhr" to "12:46",
      "Asr" to "14:44",
      "Maghrib" to "16:56",
      "Isha" to "18:37"
    )
  )

  @Test
  fun findsNextPrayerBeforeFajrAndMidday() {
    val beforeFajr = PrayerScheduleHelper.findNextPrayer(listOf(day1, day2), nowMs = 500L)
    assertNotNull(beforeFajr)
    assertEquals("Fajr", beforeFajr?.entry?.name)

    val beforeAsr = PrayerScheduleHelper.findNextPrayer(listOf(day1, day2), nowMs = 3_500L)
    assertEquals("Asr", beforeAsr?.entry?.name)
  }

  @Test
  fun skipsSunriseWhenSelectingAlertablePrayer() {
    val afterFajr = PrayerScheduleHelper.findNextPrayer(
      days = listOf(day1, day2),
      nowMs = 1_500L,
      includeSunrise = false
    )
    assertEquals("Dhuhr", afterFajr?.entry?.name)
  }

  @Test
  fun rollsOverToNextDayFajrAfterIsha() {
    val afterIsha = PrayerScheduleHelper.findNextPrayer(listOf(day1, day2), nowMs = 7_000L)
    assertEquals("Fajr", afterIsha?.entry?.name)
    assertEquals("2026-12-15", afterIsha?.date)
  }

  @Test
  fun formatsRemainingDurationConcise() {
    assertEquals("45m", PrayerScheduleHelper.formatRemainingShort(45 * 60_000L))
    assertEquals("2h05", PrayerScheduleHelper.formatRemainingShort(125 * 60_000L))
  }
}
