package com.prayerwatch.app.sync

import android.content.Context
import com.google.android.gms.wearable.Wearable
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.data.WatchStorage.toJsonObject
import com.prayerwatch.app.data.ZikrSessionRecord
import kotlinx.coroutines.tasks.await

object WatchSyncClient {
  const val PATH_PRAYER_SCHEDULE = "/prayer/schedule"
  const val PATH_ZIKR_CONFIG = "/zikr/config"
  const val PATH_ZIKR_SESSION = "/zikr/session"

  suspend fun sendZikrSession(context: Context, session: ZikrSessionRecord): Boolean {
    val json = session.toJsonObject().toString()
    val sent = sendMessageToConnectedNodes(context, json)
    if (!sent) {
      WatchStorage.enqueuePendingSession(context, session)
    }
    return sent
  }

  suspend fun flushPendingSessions(context: Context): Boolean {
    val pending = WatchStorage.peekPendingSessionJsons(context)
    if (pending.isEmpty()) return true
    for (json in pending) {
      if (!sendMessageToConnectedNodes(context, json)) {
        return false
      }
    }
    WatchStorage.clearPendingSessions(context)
    return true
  }

  private suspend fun sendMessageToConnectedNodes(context: Context, jsonPayload: String): Boolean {
    return try {
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      if (nodes.isEmpty()) return false
      val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
      val messageClient = Wearable.getMessageClient(context)
      var delivered = false
      for (node in nodes) {
        messageClient.sendMessage(node.id, PATH_ZIKR_SESSION, bytes).await()
        delivered = true
      }
      delivered
    } catch (_: Exception) {
      false
    }
  }
}
