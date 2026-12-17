package expo.modules.wearsync

import android.content.Context
import android.content.Intent
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import expo.modules.wearsync.quran.QuranPlaybackService
import org.json.JSONArray

class PhoneWearListenerService : WearableListenerService() {

  override fun onMessageReceived(messageEvent: MessageEvent) {
    when (messageEvent.path) {
      PATH_ZIKR_SESSION -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        persistAndNotify(json)
      }
      QuranPlaybackService.PATH_QURAN_COMMAND -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        QuranPlaybackService.handleWatchCommandJson(applicationContext, json)
      }
      QuranPlaybackService.PATH_QURAN_WATCH_CATALOG -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        saveAndNotifyWatchCatalog(json)
      }
      PATH_FASTING_RESPONSE -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        persistAndNotifyFastingResponse(json)
      }
      else -> super.onMessageReceived(messageEvent)
    }
  }

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    for (event in dataEvents) {
      if (event.type != DataEvent.TYPE_CHANGED) continue
      val path = event.dataItem.uri.path ?: continue
      val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
      val json = dataMap.getString("payload") ?: continue

      when (path) {
        PATH_ZIKR_SESSION -> persistAndNotify(json)
        QuranPlaybackService.PATH_QURAN_WATCH_CATALOG -> saveAndNotifyWatchCatalog(json)
        PATH_FASTING_RESPONSE -> persistAndNotifyFastingResponse(json)
      }
    }
  }

  private fun persistAndNotify(jsonPayload: String) {
    enqueuePendingSession(applicationContext, jsonPayload)
    val intent = Intent(ACTION_ZIKR_SESSION_RECEIVED).apply {
      setPackage(packageName)
      putExtra(EXTRA_PAYLOAD, jsonPayload)
    }
    sendBroadcast(intent)
  }

  private fun saveAndNotifyWatchCatalog(jsonPayload: String) {
    saveWatchQuranCatalog(applicationContext, jsonPayload)
    val intent = Intent(ACTION_WATCH_QURAN_CATALOG_UPDATED).apply {
      setPackage(packageName)
      putExtra(EXTRA_PAYLOAD, jsonPayload)
    }
    sendBroadcast(intent)
  }

  private fun persistAndNotifyFastingResponse(jsonPayload: String) {
    enqueuePendingFastingResponse(applicationContext, jsonPayload)
    val intent = Intent(ACTION_FASTING_RESPONSE_RECEIVED).apply {
      setPackage(packageName)
      putExtra(EXTRA_PAYLOAD, jsonPayload)
    }
    sendBroadcast(intent)
  }

  companion object {
    const val PATH_ZIKR_SESSION = "/zikr/session"
    const val PATH_FASTING_RESPONSE = "/fasting/response"
    const val PATH_FASTING_TEST_PROMPT = "/fasting/test_prompt"
    const val ACTION_ZIKR_SESSION_RECEIVED = "expo.modules.wearsync.ZIKR_SESSION_RECEIVED"
    const val ACTION_WATCH_QURAN_CATALOG_UPDATED = "expo.modules.wearsync.WATCH_QURAN_CATALOG_UPDATED"
    const val ACTION_FASTING_RESPONSE_RECEIVED = "expo.modules.wearsync.FASTING_RESPONSE_RECEIVED"
    const val EXTRA_PAYLOAD = "payload"
    private const val PREFS_NAME = "wear_sync_queue"
    private const val KEY_PENDING = "pending_sessions"
    private const val KEY_PENDING_FASTING = "pending_fasting_responses"
    private const val KEY_WATCH_QURAN_CATALOG = "watch_quran_catalog"

    @Synchronized
    fun enqueuePendingSession(context: Context, jsonPayload: String) {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val arr = try {
        JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
      } catch (_: Exception) {
        JSONArray()
      }
      arr.put(jsonPayload)
      prefs.edit().putString(KEY_PENDING, arr.toString()).apply()
    }

    @Synchronized
    fun drainPendingSessions(context: Context): List<String> {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val raw = prefs.getString(KEY_PENDING, "[]") ?: "[]"
      prefs.edit().putString(KEY_PENDING, "[]").apply()
      val arr = try {
        JSONArray(raw)
      } catch (_: Exception) {
        return emptyList()
      }
      return List(arr.length()) { index -> arr.optString(index) }.filter { it.isNotBlank() }
    }

    @Synchronized
    fun saveWatchQuranCatalog(context: Context, jsonPayload: String) {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit().putString(KEY_WATCH_QURAN_CATALOG, jsonPayload).apply()
    }

    @Synchronized
    fun loadWatchQuranCatalog(context: Context): String {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      return prefs.getString(KEY_WATCH_QURAN_CATALOG, "[]") ?: "[]"
    }

    @Synchronized
    fun enqueuePendingFastingResponse(context: Context, jsonPayload: String) {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val arr = try {
        JSONArray(prefs.getString(KEY_PENDING_FASTING, "[]") ?: "[]")
      } catch (_: Exception) {
        JSONArray()
      }
      arr.put(jsonPayload)
      prefs.edit().putString(KEY_PENDING_FASTING, arr.toString()).apply()
    }

    @Synchronized
    fun drainPendingFastingResponses(context: Context): List<String> {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val raw = prefs.getString(KEY_PENDING_FASTING, "[]") ?: "[]"
      prefs.edit().putString(KEY_PENDING_FASTING, "[]").apply()
      val arr = try {
        JSONArray(raw)
      } catch (_: Exception) {
        return emptyList()
      }
      return List(arr.length()) { index -> arr.optString(index) }.filter { it.isNotBlank() }
    }
  }
}
