package com.prayerwatch.app.sync

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.data.WatchStorage.toJsonObject
import com.prayerwatch.app.data.ZikrSessionRecord
import com.prayerwatch.app.fasting.FastingStorage
import com.prayerwatch.app.quran.WearQuranCache
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

object WatchSyncClient {
  const val PATH_PRAYER_SCHEDULE = "/prayer/schedule"
  const val PATH_ZIKR_CONFIG = "/zikr/config"
  const val PATH_ZIKR_SESSION = "/zikr/session"

  const val PATH_QURAN_COMMAND = "/quran/command"
  const val PATH_QURAN_STATE = "/quran/state"
  const val PATH_QURAN_STOP_WATCH = "/quran/stop_watch"
  const val PATH_QURAN_BUNDLE_PREFIX = "/quran/bundle"
  const val PATH_QURAN_WATCH_CATALOG = "/quran/watch_catalog"
  const val PATH_QURAN_DELETE_CACHE = "/quran/delete_cache"

  const val PATH_FASTING_CONFIG = "/fasting/config"
  const val PATH_FASTING_RESPONSE = "/fasting/response"
  const val PATH_FASTING_TEST_PROMPT = "/fasting/test_prompt"

  suspend fun sendZikrSession(context: Context, session: ZikrSessionRecord): Boolean {
    val json = session.toJsonObject().toString()
    val sent = sendMessageToConnectedNodes(context, PATH_ZIKR_SESSION, json)
    if (!sent) {
      WatchStorage.enqueuePendingSession(context, session)
    }
    return sent
  }

  suspend fun flushPendingSessions(context: Context): Boolean {
    val pending = WatchStorage.peekPendingSessionJsons(context)
    if (pending.isEmpty()) return true
    for (json in pending) {
      if (!sendMessageToConnectedNodes(context, PATH_ZIKR_SESSION, json)) {
        return false
      }
    }
    WatchStorage.clearPendingSessions(context)
    return true
  }

  suspend fun sendQuranCommand(context: Context, payload: JSONObject): Boolean {
    return sendMessageToConnectedNodes(context, PATH_QURAN_COMMAND, payload.toString())
  }

  suspend fun sendFastingResponse(
    context: Context,
    targetDateIso: String,
    decision: String
  ): Boolean {
    val json = JSONObject().apply {
      put("date", targetDateIso)
      put("decision", decision)
      put("respondedAt", System.currentTimeMillis())
    }.toString()
    val sent = sendMessageToConnectedNodes(context, PATH_FASTING_RESPONSE, json)
    if (!sent) {
      FastingStorage.enqueuePendingResponse(context, json)
    }
    return sent
  }

  suspend fun flushPendingFastingResponses(context: Context): Boolean {
    val pending = FastingStorage.peekPendingResponses(context)
    if (pending.isEmpty()) return true
    for (json in pending) {
      if (!sendMessageToConnectedNodes(context, PATH_FASTING_RESPONSE, json)) {
        return false
      }
    }
    FastingStorage.clearPendingResponses(context)
    return true
  }

  suspend fun publishWatchQuranCatalog(context: Context): Boolean {
    return try {
      val entries = WearQuranCache.refresh(context)
      val json = WearQuranCache.toCatalogJson(entries)
      sendMessageToConnectedNodes(context, PATH_QURAN_WATCH_CATALOG, json)
      val req = PutDataMapRequest.create(PATH_QURAN_WATCH_CATALOG).apply {
        dataMap.putString("payload", json)
        dataMap.putLong("updatedAt", System.currentTimeMillis())
      }.asPutDataRequest().setUrgent()
      Wearable.getDataClient(context).putDataItem(req).await()
      true
    } catch (_: Exception) {
      false
    }
  }

  private suspend fun sendMessageToConnectedNodes(
    context: Context,
    path: String,
    jsonPayload: String
  ): Boolean {
    return try {
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      if (nodes.isEmpty()) return false
      val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
      val messageClient = Wearable.getMessageClient(context)
      var delivered = false
      for (node in nodes) {
        messageClient.sendMessage(node.id, path, bytes).await()
        delivered = true
      }
      delivered
    } catch (_: Exception) {
      false
    }
  }
}
