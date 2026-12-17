package com.prayerwatch.app.data

object TapSensitivity {
  const val MIN = 1
  const val MAX = 100
  const val LOW = 25
  const val MEDIUM = 60
  const val HIGH = 90

  fun clamp(level: Int): Int = level.coerceIn(MIN, MAX)

  fun fromWireAny(raw: Any?): Int = when (raw) {
    is Number -> clamp(raw.toInt())
    is String -> when (raw.trim().lowercase()) {
      "low" -> LOW
      "medium" -> MEDIUM
      "high" -> HIGH
      else -> clamp(raw.trim().toIntOrNull() ?: MEDIUM)
    }
    else -> MEDIUM
  }

  fun labelFor(level: Int): String = when {
    level < 35 -> "Ferme"
    level < 75 -> "Équilibrée"
    else -> "Légère"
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
  val tapSensitivity: Int,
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
