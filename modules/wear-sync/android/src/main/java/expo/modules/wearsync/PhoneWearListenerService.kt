package expo.modules.wearsync

import android.content.Context
import android.content.Intent
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONArray

class PhoneWearListenerService : WearableListenerService() {

  override fun onMessageReceived(messageEvent: MessageEvent) {
    if (messageEvent.path == PATH_ZIKR_SESSION) {
      val json = String(messageEvent.data, Charsets.UTF_8)
      persistAndNotify(json)
    } else {
      super.onMessageReceived(messageEvent)
    }
  }

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    for (event in dataEvents) {
      if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == PATH_ZIKR_SESSION) {
        val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
        val json = dataMap.getString("payload") ?: continue
        persistAndNotify(json)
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

  companion object {
    const val PATH_ZIKR_SESSION = "/zikr/session"
    const val ACTION_ZIKR_SESSION_RECEIVED = "expo.modules.wearsync.ZIKR_SESSION_RECEIVED"
    const val EXTRA_PAYLOAD = "payload"
    private const val PREFS_NAME = "wear_sync_queue"
    private const val KEY_PENDING = "pending_sessions"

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
  }
}
