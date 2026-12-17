package com.prayerwatch.app.fasting

import com.prayerwatch.app.data.PrayerDaySchedule
import java.util.Calendar
import java.util.TimeZone

object FastingScheduleHelper {

  fun isoWeekdayFor(isoDate: String, tz: TimeZone = TimeZone.getDefault()): Int {
    val cal = parseIsoToCalendar(isoDate, tz) ?: return 1
    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2 .. Sat=7
    return if (dayOfWeek == Calendar.SUNDAY) 7 else dayOfWeek - 1
  }

  fun resolveStatus(
    isoDate: String,
    config: FastingConfigPayload,
    localWatchDecisions: Map<String, String> = emptyMap(),
    tz: TimeZone = TimeZone.getDefault()
  ): String {
    localWatchDecisions[isoDate]?.let { return it }
    config.dateOverrides[isoDate]?.let { return it }
    val isoDow = isoWeekdayFor(isoDate, tz)
    if (config.weeklyDays.contains(isoDow)) return STATUS_PLANNED
    return STATUS_NONE
  }

  /**
   * Finds the earliest evening prompt (day D-1 at evePromptTime) for any day D
   * in the next [horizonDays] whose resolved status is PLANNED (not yet confirmed or skipped).
   */
  fun findNextEvePrompt(
    config: FastingConfigPayload,
    localWatchDecisions: Map<String, String> = emptyMap(),
    nowMs: Long = System.currentTimeMillis(),
    horizonDays: Int = 35,
    tz: TimeZone = TimeZone.getDefault()
  ): UpcomingEvePrompt? {
    val (hour, minute) = parseHhMm(config.evePromptTime)
    val baseCal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }

    for (offset in 0..horizonDays) {
      val promptCal = (baseCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, offset)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      val triggerMs = promptCal.timeInMillis
      if (triggerMs <= nowMs) continue

      val targetCal = (promptCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, 1)
      }
      val targetIso = formatCalendarIso(targetCal)
      val status = resolveStatus(targetIso, config, localWatchDecisions, tz)
      if (status == STATUS_PLANNED) {
        return UpcomingEvePrompt(targetDateIso = targetIso, triggerAtMs = triggerMs)
      }
    }
    return null
  }

  /**
   * Finds the earliest upcoming Suhoor / Fajr (start) / Maghrib (Iftar) milestone
   * across all CONFIRMED fasting days present in the synced prayer schedule.
   */
  fun findNextFastingMilestone(
    config: FastingConfigPayload,
    prayerDays: List<PrayerDaySchedule>,
    localWatchDecisions: Map<String, String> = emptyMap(),
    nowMs: Long = System.currentTimeMillis(),
    tz: TimeZone = TimeZone.getDefault()
  ): UpcomingFastingMilestone? {
    var best: UpcomingFastingMilestone? = null

    for (day in prayerDays) {
      val status = resolveStatus(day.date, config, localWatchDecisions, tz)
      if (status != STATUS_CONFIRMED) continue

      val fajrLabel = day.times["Fajr"] ?: "--:--"
      val maghribLabel = day.times["Maghrib"] ?: "--:--"

      val candidates = mutableListOf<UpcomingFastingMilestone>()
      if (config.suhoorMinutesBeforeFajr > 0 && day.fajr > 0L) {
        val suhoorMs = day.fajr - config.suhoorMinutesBeforeFajr * 60_000L
        if (suhoorMs > nowMs) {
          candidates += UpcomingFastingMilestone(
            targetDateIso = day.date,
            type = FastingMilestoneType.SUHOOR,
            triggerAtMs = suhoorMs,
            fajrTimeLabel = fajrLabel,
            maghribTimeLabel = maghribLabel,
            suhoorMinutes = config.suhoorMinutesBeforeFajr
          )
        }
      }
      if (day.fajr > nowMs) {
        candidates += UpcomingFastingMilestone(
          targetDateIso = day.date,
          type = FastingMilestoneType.FAJR_START,
          triggerAtMs = day.fajr,
          fajrTimeLabel = fajrLabel,
          maghribTimeLabel = maghribLabel,
          suhoorMinutes = config.suhoorMinutesBeforeFajr
        )
      }
      if (day.maghrib > nowMs) {
        candidates += UpcomingFastingMilestone(
          targetDateIso = day.date,
          type = FastingMilestoneType.MAGHRIB_IFTAR,
          triggerAtMs = day.maghrib,
          fajrTimeLabel = fajrLabel,
          maghribTimeLabel = maghribLabel,
          suhoorMinutes = config.suhoorMinutesBeforeFajr
        )
      }

      for (c in candidates) {
        if (best == null || c.triggerAtMs < best.triggerAtMs) {
          best = c
        }
      }
    }
    return best
  }

  fun parseHhMm(hhmm: String): Pair<Int, Int> {
    val parts = hhmm.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 21
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return h to m
  }

  fun formatFrenchDateShort(isoDate: String, tz: TimeZone = TimeZone.getDefault()): String {
    val cal = parseIsoToCalendar(isoDate, tz) ?: return isoDate
    val days = arrayOf("Dim.", "Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.")
    val months = arrayOf(
      "janv.", "févr.", "mars", "avr.", "mai", "juin",
      "juil.", "août", "sept.", "oct.", "nov.", "déc."
    )
    val dow = days[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
    val dom = cal.get(Calendar.DAY_OF_MONTH)
    val mon = months[cal.get(Calendar.MONTH).coerceIn(0, 11)]
    return "$dow $dom $mon"
  }

  private fun parseIsoToCalendar(isoDate: String, tz: TimeZone): Calendar? {
    val parts = isoDate.split("-")
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    return Calendar.getInstance(tz).apply {
      set(Calendar.YEAR, y)
      set(Calendar.MONTH, m - 1)
      set(Calendar.DAY_OF_MONTH, d)
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
  }

  private fun formatCalendarIso(cal: Calendar): String {
    val y = cal.get(Calendar.YEAR)
    val m = (cal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
    val d = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
    return "$y-$m-$d"
  }
}
