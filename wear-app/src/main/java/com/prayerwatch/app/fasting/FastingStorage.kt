package com.prayerwatch.app.fasting

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object FastingStorage {
  private const val PREFS_NAME = "fasting_watch_prefs"
  private const val KEY_CONFIG_JSON = "fasting_config_json"
  private const val KEY_LOCAL_DECISIONS = "fasting_local_decisions"
  private const val KEY_PENDING_RESPONSES = "fasting_pending_responses"

  fun saveConfigJson(context: Context, json: String) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_CONFIG_JSON, json).apply()
    // Prune local decisions older than the newly synced phone config updatedAt
    val parsed = FastingConfigPayload.fromJson(json) ?: return
    pruneLocalDecisionsOlderThan(context, parsed.updatedAt)
  }

  fun loadConfig(context: Context): FastingConfigPayload? {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return null
    return FastingConfigPayload.fromJson(raw)
  }

  @Synchronized
  fun recordLocalDecision(
    context: Context,
    targetDateIso: String,
    decision: String,
    timestampMs: Long = System.currentTimeMillis()
  ) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val obj = try {
      JSONObject(prefs.getString(KEY_LOCAL_DECISIONS, "{}") ?: "{}")
    } catch (_: Exception) {
      JSONObject()
    }
    obj.put(
      targetDateIso,
      JSONObject().apply {
        put("decision", decision)
        put("ts", timestampMs)
      }
    )
    prefs.edit().putString(KEY_LOCAL_DECISIONS, obj.toString()).apply()
  }

  @Synchronized
  fun loadLocalDecisions(context: Context): Map<String, String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val obj = try {
      JSONObject(prefs.getString(KEY_LOCAL_DECISIONS, "{}") ?: "{}")
    } catch (_: Exception) {
      return emptyMap()
    }
    val map = mutableMapOf<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val date = keys.next()
      val entry = obj.optJSONObject(date)
      val decision = entry?.optString("decision", "") ?: ""
      if (decision == STATUS_CONFIRMED || decision == STATUS_SKIPPED) {
        map[date] = decision
      }
    }
    return map
  }

  @Synchronized
  private fun pruneLocalDecisionsOlderThan(context: Context, phoneUpdatedAt: Long) {
    if (phoneUpdatedAt <= 0L) return
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val obj = try {
      JSONObject(prefs.getString(KEY_LOCAL_DECISIONS, "{}") ?: "{}")
    } catch (_: Exception) {
      return
    }
    val kept = JSONObject()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val date = keys.next()
      val entry = obj.optJSONObject(date) ?: continue
      if (entry.optLong("ts", 0L) > phoneUpdatedAt) {
        kept.put(date, entry)
      }
    }
    prefs.edit().putString(KEY_LOCAL_DECISIONS, kept.toString()).apply()
  }

  @Synchronized
  fun enqueuePendingResponse(context: Context, responseJson: String) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val arr = try {
      JSONArray(prefs.getString(KEY_PENDING_RESPONSES, "[]") ?: "[]")
    } catch (_: Exception) {
      JSONArray()
    }
    arr.put(responseJson)
    prefs.edit().putString(KEY_PENDING_RESPONSES, arr.toString()).apply()
  }

  @Synchronized
  fun peekPendingResponses(context: Context): List<String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val arr = try {
      JSONArray(prefs.getString(KEY_PENDING_RESPONSES, "[]") ?: "[]")
    } catch (_: Exception) {
      return emptyList()
    }
    return List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
  }

  @Synchronized
  fun clearPendingResponses(context: Context) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_PENDING_RESPONSES, "[]").apply()
  }
}
