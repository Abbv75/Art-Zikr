package com.prayerwatch.app.prayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prayerwatch.app.fasting.FastingAlarmScheduler

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
      PrayerAlarmScheduler.scheduleUpcoming(context)
      FastingAlarmScheduler.scheduleAll(context)
    }
  }
}
