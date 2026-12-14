package com.prayerwatch.app.sync

import android.content.ComponentName
import android.content.Intent
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.WearableListenerService
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.prayer.PrayerAlarmScheduler
import com.prayerwatch.app.prayer.PrayerComplicationService
import com.prayerwatch.app.prayer.PrayerTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WatchWearListenerService : WearableListenerService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    var prayerUpdated = false
    var zikrUpdated = false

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

    if (prayerUpdated || zikrUpdated) {
      sendBroadcast(Intent(ACTION_DATA_SYNCED).setPackage(packageName))
    }
  }

  override fun onPeerConnected(peer: Node) {
    scope.launch {
      WatchSyncClient.flushPendingSessions(applicationContext)
    }
  }

  companion object {
    const val ACTION_DATA_SYNCED = "com.prayerwatch.app.ACTION_DATA_SYNCED"
  }
}
