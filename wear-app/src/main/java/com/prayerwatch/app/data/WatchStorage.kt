package com.prayerwatch.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object WatchStorage {
  private const val PREFS_NAME = "prayer_watch_wear_store"
  private const val KEY_PRAYER_JSON = "prayer_payload_json"
  private const val KEY_ZIKR_CONFIG_JSON = "zikr_config_json"
  private const val KEY_SENSITIVITY_OVERRIDE = "sensitivity_override"
  private const val KEY_SENSITIVITY_LEVEL_OVERRIDE = "sensitivity_level_override"
  private const val KEY_PENDING_SESSIONS = "pending_zikr_sessions"
  private const val KEY_SLEEP_BASELINE_STEPS = "sleep_baseline_steps"
  private const val KEY_SLEEP_BASELINE_PRAYER_MS = "sleep_baseline_prayer_ms"
  private const val KEY_LAST_AWAKE_MS = "last_awake_ms"

  val defaultZikrItems = listOf(
    ZikrItem("subhanallah", "SubhanAllah", "سبحان الله", 33),
    ZikrItem("alhamdulillah", "Alhamdulillah", "الحمد لله", 33),
    ZikrItem("allahuakbar", "Allahu Akbar", "الله أكبر", 33)
  )

  fun savePrayerPayloadJson(context: Context, json: String) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_PRAYER_JSON, json)
      .apply()
  }

  fun loadPrayerPayload(context: Context): PrayerSchedulePayload? {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_PRAYER_JSON, null) ?: return null
    return try {
      val root = JSONObject(raw)
      val daysArr = root.optJSONArray("days") ?: JSONArray()
      val days = List(daysArr.length()) { idx ->
        val obj = daysArr.getJSONObject(idx)
        val timesObj = obj.optJSONObject("times") ?: JSONObject()
        val timesMap = mutableMapOf<String, String>()
        for (key in listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")) {
          if (timesObj.has(key)) {
            timesMap[key] = timesObj.getString(key)
          }
        }
        PrayerDaySchedule(
          date = obj.getString("date"),
          fajr = obj.getLong("fajr"),
          sunrise = obj.getLong("sunrise"),
          dhuhr = obj.getLong("dhuhr"),
          asr = obj.getLong("asr"),
          maghrib = obj.getLong("maghrib"),
          isha = obj.getLong("isha"),
          times = timesMap
        )
      }
      val sleepPrayersArr = root.optJSONArray("sleepWakePrayers")
      val sleepPrayers = if (sleepPrayersArr != null) {
        List(sleepPrayersArr.length()) { idx -> sleepPrayersArr.optString(idx) }
          .filter { it.isNotBlank() }
      } else {
        listOf("Fajr")
      }
      PrayerSchedulePayload(
        updatedAt = root.optLong("updatedAt", 0L),
        locationLabel = root.optString("locationLabel", "Synchronisé"),
        reminderMinutesBefore = root.optInt("reminderMinutesBefore", 10),
        sleepWakeEnabled = root.optBoolean("sleepWakeEnabled", true),
        sleepWakeDelayMinutes = root.optInt("sleepWakeDelayMinutes", 20).coerceAtLeast(1),
        sleepWakePrayers = sleepPrayers,
        days = days
      )
    } catch (_: Exception) {
      null
    }
  }

  fun saveZikrConfigJson(context: Context, json: String) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_ZIKR_CONFIG_JSON, json)
      .remove(KEY_SENSITIVITY_OVERRIDE)
      .remove(KEY_SENSITIVITY_LEVEL_OVERRIDE)
      .apply()
  }

  private fun readSensitivityOverride(prefs: android.content.SharedPreferences): Int? {
    if (prefs.contains(KEY_SENSITIVITY_LEVEL_OVERRIDE)) {
      return TapSensitivity.clamp(prefs.getInt(KEY_SENSITIVITY_LEVEL_OVERRIDE, TapSensitivity.MEDIUM))
    }
    val legacy = prefs.getString(KEY_SENSITIVITY_OVERRIDE, null) ?: return null
    return TapSensitivity.fromWireAny(legacy)
  }

  fun loadZikrConfig(context: Context): ZikrConfigPayload {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val overrideLevel = readSensitivityOverride(prefs)
    val raw = prefs.getString(KEY_ZIKR_CONFIG_JSON, null)
    if (raw == null) {
      return ZikrConfigPayload(
        updatedAt = 0L,
        tapSensitivity = overrideLevel ?: TapSensitivity.MEDIUM,
        items = defaultZikrItems
      )
    }
    return try {
      val root = JSONObject(raw)
      val itemsArr = root.optJSONArray("items") ?: JSONArray()
      val items = List(itemsArr.length()) { idx ->
        val obj = itemsArr.getJSONObject(idx)
        ZikrItem(
          id = obj.getString("id"),
          label = obj.getString("label"),
          arabic = obj.optString("arabic", obj.getString("label")),
          defaultTarget = obj.optInt("defaultTarget", 33)
        )
      }.ifEmpty { defaultZikrItems }

      val syncedLevel = TapSensitivity.fromWireAny(root.opt("tapSensitivity"))
      ZikrConfigPayload(
        updatedAt = root.optLong("updatedAt", 0L),
        tapSensitivity = overrideLevel ?: syncedLevel,
        items = items
      )
    } catch (_: Exception) {
      ZikrConfigPayload(0L, overrideLevel ?: TapSensitivity.MEDIUM, defaultZikrItems)
    }
  }

  fun saveSensitivityOverride(context: Context, sensitivityLevel: Int) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_SENSITIVITY_LEVEL_OVERRIDE, TapSensitivity.clamp(sensitivityLevel))
      .apply()
  }

  @Synchronized
  fun enqueuePendingSession(context: Context, session: ZikrSessionRecord) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val arr = try {
      JSONArray(prefs.getString(KEY_PENDING_SESSIONS, "[]") ?: "[]")
    } catch (_: Exception) {
      JSONArray()
    }
    arr.put(session.toJsonObject())
    prefs.edit().putString(KEY_PENDING_SESSIONS, arr.toString()).apply()
  }

  @Synchronized
  fun peekPendingSessionJsons(context: Context): List<String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_PENDING_SESSIONS, "[]") ?: "[]"
    return try {
      val arr = JSONArray(raw)
      List(arr.length()) { idx -> arr.getJSONObject(idx).toString() }
    } catch (_: Exception) {
      emptyList()
    }
  }

  @Synchronized
  fun clearPendingSessions(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_PENDING_SESSIONS, "[]")
      .apply()
  }

  fun saveSleepBaseline(context: Context, prayerEpochMs: Long, stepCount: Int?) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putLong(KEY_SLEEP_BASELINE_PRAYER_MS, prayerEpochMs)
      .putInt(KEY_SLEEP_BASELINE_STEPS, stepCount ?: -1)
      .apply()
  }

  fun loadSleepBaselineSteps(context: Context, expectedPrayerMs: Long): Int? {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val storedPrayerMs = prefs.getLong(KEY_SLEEP_BASELINE_PRAYER_MS, -1L)
    if (storedPrayerMs != expectedPrayerMs) return null
    val steps = prefs.getInt(KEY_SLEEP_BASELINE_STEPS, -1)
    return if (steps >= 0) steps else null
  }

  fun markUserAwake(context: Context, timestampMs: Long = System.currentTimeMillis()) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putLong(KEY_LAST_AWAKE_MS, timestampMs)
      .apply()
  }

  fun getLastAwakeAt(context: Context): Long {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getLong(KEY_LAST_AWAKE_MS, 0L)
  }

  fun ZikrSessionRecord.toJsonObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("zikrId", zikrId)
    put("zikrLabel", zikrLabel)
    put("count", count)
    put("target", target)
    put("source", source)
    put("startedAt", startedAt)
    put("endedAt", endedAt)
  }
}
