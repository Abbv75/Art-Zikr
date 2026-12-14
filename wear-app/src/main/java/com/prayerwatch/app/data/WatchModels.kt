package com.prayerwatch.app.data

enum class TapSensitivity {
  LOW,
  MEDIUM,
  HIGH;

  companion object {
    fun fromWire(value: String?): TapSensitivity = when (value?.lowercase()) {
      "low" -> LOW
      "high" -> HIGH
      else -> MEDIUM
    }
  }
}

data class PrayerEntry(
  val name: String,
  val timeLabel: String,
  val epochMs: Long
)

data class PrayerDaySchedule(
  val date: String,
  val fajr: Long,
  val sunrise: Long,
  val dhuhr: Long,
  val asr: Long,
  val maghrib: Long,
  val isha: Long,
  val times: Map<String, String>
) {
  fun orderedEntries(): List<PrayerEntry> = listOf(
    PrayerEntry("Fajr", times["Fajr"] ?: "--:--", fajr),
    PrayerEntry("Shuruq", times["Sunrise"] ?: "--:--", sunrise),
    PrayerEntry("Dhuhr", times["Dhuhr"] ?: "--:--", dhuhr),
    PrayerEntry("Asr", times["Asr"] ?: "--:--", asr),
    PrayerEntry("Maghrib", times["Maghrib"] ?: "--:--", maghrib),
    PrayerEntry("Isha", times["Isha"] ?: "--:--", isha)
  )

  fun alertableEntries(): List<PrayerEntry> = listOf(
    PrayerEntry("Fajr", times["Fajr"] ?: "--:--", fajr),
    PrayerEntry("Dhuhr", times["Dhuhr"] ?: "--:--", dhuhr),
    PrayerEntry("Asr", times["Asr"] ?: "--:--", asr),
    PrayerEntry("Maghrib", times["Maghrib"] ?: "--:--", maghrib),
    PrayerEntry("Isha", times["Isha"] ?: "--:--", isha)
  )
}

data class PrayerSchedulePayload(
  val updatedAt: Long,
  val locationLabel: String,
  val reminderMinutesBefore: Int,
  val sleepWakeEnabled: Boolean = true,
  val sleepWakeDelayMinutes: Int = 20,
  val sleepWakePrayers: List<String> = listOf("Fajr"),
  val days: List<PrayerDaySchedule>
)

data class ZikrItem(
  val id: String,
  val label: String,
  val arabic: String,
  val defaultTarget: Int
)

data class ZikrConfigPayload(
  val updatedAt: Long,
  val tapSensitivity: TapSensitivity,
  val items: List<ZikrItem>
)

data class ZikrSessionRecord(
  val id: String,
  val zikrId: String,
  val zikrLabel: String,
  val count: Int,
  val target: Int,
  val source: String,
  val startedAt: Long,
  val endedAt: Long
)
