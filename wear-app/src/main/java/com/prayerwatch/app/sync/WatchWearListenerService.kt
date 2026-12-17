package com.prayerwatch.app.sync

import android.content.ComponentName
import android.content.Intent
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.fasting.FastingAlarmScheduler
import com.prayerwatch.app.fasting.FastingNotificationReceiver
import com.prayerwatch.app.fasting.FastingStorage
import com.prayerwatch.app.prayer.PrayerAlarmScheduler
import com.prayerwatch.app.prayer.PrayerComplicationService
import com.prayerwatch.app.prayer.PrayerTileService
import com.prayerwatch.app.quran.RemoteQuranStateStore
import com.prayerwatch.app.quran.WearQuranCache
import com.prayerwatch.app.quran.WearQuranPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

class WatchWearListenerService : WearableListenerService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onMessageReceived(messageEvent: MessageEvent) {
    when (messageEvent.path) {
      WatchSyncClient.PATH_QURAN_STATE -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        RemoteQuranStateStore.updateFromJson(json)
      }
      WatchSyncClient.PATH_QURAN_STOP_WATCH -> {
        WearQuranPlaybackService.stop(applicationContext)
      }
      WatchSyncClient.PATH_QURAN_DELETE_CACHE -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        scope.launch {
          try {
            val obj = JSONObject(json)
            val reciterId = obj.optString("reciterId", "")
            val surahNum = obj.optInt("surahNumber", 0)
            if (reciterId.isNotBlank() && surahNum in 1..114) {
              WearQuranCache.deleteSurah(applicationContext, reciterId, surahNum)
              WatchSyncClient.publishWatchQuranCatalog(applicationContext)
            }
          } catch (_: Exception) {
          }
        }
      }
      WatchSyncClient.PATH_FASTING_TEST_PROMPT -> {
        val json = String(messageEvent.data, Charsets.UTF_8)
        try {
          val obj = JSONObject(json)
          val date = obj.optString("date", "")
          if (date.isNotBlank()) {
            FastingNotificationReceiver.showEvePromptNotification(applicationContext, date)
          }
        } catch (_: Exception) {
        }
      }
      else -> super.onMessageReceived(messageEvent)
    }
  }

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    var prayerUpdated = false
    var zikrUpdated = false
    var fastingUpdated = false

    for (event in dataEvents) {
      if (event.type != DataEvent.TYPE_CHANGED) continue
      val path = event.dataItem.uri.path ?: continue
      val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
      val payload = dataMap.getString("payload") ?: continue

      when (path) {
        WatchSyncClient.PATH_PRAYER_SCHEDULE -> {
          WatchStorage.savePrayerPayloadJson(applicationContext, payload)
          prayerUpdated = true
        }
        WatchSyncClient.PATH_ZIKR_CONFIG -> {
          WatchStorage.saveZikrConfigJson(applicationContext, payload)
          zikrUpdated = true
        }
        WatchSyncClient.PATH_QURAN_STATE -> {
          RemoteQuranStateStore.updateFromJson(payload)
        }
        WatchSyncClient.PATH_FASTING_CONFIG -> {
          FastingStorage.saveConfigJson(applicationContext, payload)
          fastingUpdated = true
        }
      }
    }

    if (prayerUpdated) {
      PrayerAlarmScheduler.scheduleUpcoming(applicationContext)
      TileService.getUpdater(applicationContext).requestUpdate(PrayerTileService::class.java)
      ComplicationDataSourceUpdateRequester.create(
        applicationContext,
        ComponentName(applicationContext, PrayerComplicationService::class.java)
      ).requestUpdateAll()
    }

    if (prayerUpdated || fastingUpdated) {
      FastingAlarmScheduler.scheduleAll(applicationContext)
    }

    if (prayerUpdated || zikrUpdated) {
      sendBroadcast(Intent(ACTION_DATA_SYNCED).setPackage(packageName))
    }
  }

  override fun onChannelOpened(channel: ChannelClient.Channel) {
    val path = channel.path
    if (!path.startsWith(WatchSyncClient.PATH_QURAN_BUNDLE_PREFIX)) {
      super.onChannelOpened(channel)
      return
    }
    // Path format: /quran/bundle/{reciterId}/{surahNumber}/{totalAyahs}
    val parts = path.removePrefix(WatchSyncClient.PATH_QURAN_BUNDLE_PREFIX).trim('/').split("/")
    val reciterId = parts.getOrNull(0) ?: return
    val surahNum = parts.getOrNull(1)?.toIntOrNull() ?: return

    scope.launch {
      val channelClient = Wearable.getChannelClient(applicationContext)
      try {
        val inputStream = channelClient.getInputStream(channel).await()
        inputStream.use { stream ->
          WearQuranCache.importZipStream(applicationContext, reciterId, surahNum, stream)
        }
        WatchSyncClient.publishWatchQuranCatalog(applicationContext)
      } catch (_: Exception) {
      } finally {
        try {
          channelClient.close(channel).await()
        } catch (_: Exception) {
        }
      }
    }
  }

  override fun onPeerConnected(peer: Node) {
    scope.launch {
      WatchSyncClient.flushPendingSessions(applicationContext)
      WatchSyncClient.flushPendingFastingResponses(applicationContext)
      WatchSyncClient.publishWatchQuranCatalog(applicationContext)
    }
  }

  companion object {
    const val ACTION_DATA_SYNCED = "com.prayerwatch.app.ACTION_DATA_SYNCED"
  }
}
