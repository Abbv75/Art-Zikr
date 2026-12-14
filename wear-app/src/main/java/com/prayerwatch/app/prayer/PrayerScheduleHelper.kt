package com.prayerwatch.app.prayer

import com.prayerwatch.app.data.PrayerDaySchedule
import com.prayerwatch.app.data.PrayerEntry
import com.prayerwatch.app.data.PrayerSchedulePayload
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NextPrayerInfo(
  val entry: PrayerEntry,
  val date: String,
  val remainingMs: Long
)

object PrayerScheduleHelper {

  fun findDaySchedule(payload: PrayerSchedulePayload?, nowMs: Long = System.currentTimeMillis()): PrayerDaySchedule? {
    if (payload == null || payload.days.isEmpty()) return null
    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    return payload.days.firstOrNull { it.date == todayIso } ?: payload.days.firstOrNull()
  }

  fun findNextPrayer(
    days: List<PrayerDaySchedule>,
    nowMs: Long = System.currentTimeMillis(),
    includeSunrise: Boolean = true
  ): NextPrayerInfo? {
    for (day in days) {
      val candidates = if (includeSunrise) day.orderedEntries() else day.alertableEntries()
      for (entry in candidates) {
        if (entry.epochMs > nowMs) {
          return NextPrayerInfo(
            entry = entry,
            date = day.date,
            remainingMs = entry.epochMs - nowMs
          )
        }
      }
    }
    return null
  }

  fun formatRemainingShort(remainingMs: Long): String {
    if (remainingMs <= 0) return "Maintenant"
    val totalMinutes = remainingMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0) "${hours}h${minutes.toString().padStart(2, '0')}" else "${minutes}m"
  }
}
