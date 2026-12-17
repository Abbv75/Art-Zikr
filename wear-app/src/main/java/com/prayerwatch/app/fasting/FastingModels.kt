package com.prayerwatch.app.fasting

import org.json.JSONArray
import org.json.JSONObject

data class FastingConfigPayload(
  val weeklyDays: List<Int> = emptyList(), // ISO 1=Mon .. 7=Sun
  val dateOverrides: Map<String, String> = emptyMap(), // YYYY-MM-DD -> planned | confirmed | skipped
  val evePromptTime: String = "21:00",
  val suhoorMinutesBeforeFajr: Int = 30,
  val snoozeMinutes: Int = 30,
  val updatedAt: Long = 0L
) {
  companion object {
    fun fromJson(raw: String): FastingConfigPayload? {
      return try {
        val obj = JSONObject(raw)
        val weeklyArr = obj.optJSONArray("weeklyDays") ?: JSONArray()
        val weekly = buildList {
          for (i in 0 until weeklyArr.length()) {
            val d = weeklyArr.optInt(i, 0)
            if (d in 1..7) add(d)
          }
        }
        val overridesObj = obj.optJSONObject("dateOverrides") ?: JSONObject()
        val overrides = mutableMapOf<String, String>()
        val keys = overridesObj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = overridesObj.optString(k, "")
          if (v == STATUS_PLANNED || v == STATUS_CONFIRMED || v == STATUS_SKIPPED) {
            overrides[k] = v
          }
        }
        FastingConfigPayload(
          weeklyDays = weekly,
          dateOverrides = overrides,
          evePromptTime = obj.optString("evePromptTime", "21:00"),
          suhoorMinutesBeforeFajr = obj.optInt("suhoorMinutesBeforeFajr", 30).coerceIn(0, 180),
          snoozeMinutes = obj.optInt("snoozeMinutes", 30).coerceIn(5, 180),
          updatedAt = obj.optLong("updatedAt", 0L)
        )
      } catch (_: Exception) {
        null
      }
    }
  }
}

enum class FastingMilestoneType(val wire: String) {
  SUHOOR("suhoor"),
  FAJR_START("fajr_start"),
  MAGHRIB_IFTAR("maghrib_iftar");

  companion object {
    fun fromWire(value: String?): FastingMilestoneType {
      return entries.firstOrNull { it.wire == value } ?: FAJR_START
    }
  }
}

data class UpcomingEvePrompt(
  val targetDateIso: String, // YYYY-MM-DD of the fasting day (tomorrow)
  val triggerAtMs: Long
)

data class UpcomingFastingMilestone(
  val targetDateIso: String,
  val type: FastingMilestoneType,
  val triggerAtMs: Long,
  val fajrTimeLabel: String,
  val maghribTimeLabel: String,
  val suhoorMinutes: Int
)

const val STATUS_NONE = "none"
const val STATUS_PLANNED = "planned"
const val STATUS_CONFIRMED = "confirmed"
const val STATUS_SKIPPED = "skipped"
