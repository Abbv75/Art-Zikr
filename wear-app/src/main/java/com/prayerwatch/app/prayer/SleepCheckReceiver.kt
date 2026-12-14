package com.prayerwatch.app.prayer

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prayerwatch.app.data.WatchStorage

class SleepCheckReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ACTION_MARK_AWAKE -> {
        WatchStorage.markUserAwake(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(3002)
        SleepWakeService.dismissAlarm(context)
      }
      ACTION_CHECK_SLEEP -> {
        val prayerName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME) ?: "Fajr"
        val prayerTime = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_TIME) ?: ""
        val prayerEpochMs = intent.getLongExtra(PrayerAlarmScheduler.EXTRA_PRAYER_EPOCH_MS, 0L)
        SleepWakeService.evaluateSleep(context, prayerName, prayerTime, prayerEpochMs)
      }
    }
  }

  companion object {
    const val ACTION_CHECK_SLEEP = "com.prayerwatch.app.prayer.ACTION_CHECK_SLEEP"
    const val ACTION_MARK_AWAKE = "com.prayerwatch.app.prayer.ACTION_MARK_AWAKE"
  }
}
