package com.prayerwatch.app.prayer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.R
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.zikr.HapticFeedbackHelper

class PrayerAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val prayerName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME) ?: "Prière"
    val prayerTime = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_TIME) ?: ""
    val prayerEpochMs = intent.getLongExtra(PrayerAlarmScheduler.EXTRA_PRAYER_EPOCH_MS, System.currentTimeMillis())
    val isReminder = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
    val reminderMins = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_MINS, 0)

    ensureChannel(context)
    val title = if (isReminder) "Rappel : $prayerName dans $reminderMins min" else "Heure de $prayerName"
    val body = if (isReminder) "Préparez-vous pour $prayerName ($prayerTime)" else "Il est $prayerTime — Allâhu Akbar"

    val openAppIntent = PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_prayer)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setAutoCancel(true)
      .setContentIntent(openAppIntent)

    if (!isReminder) {
      val payload = WatchStorage.loadPrayerPayload(context)
      val sleepCheckArmed = payload != null &&
        payload.sleepWakeEnabled &&
        payload.sleepWakePrayers.any { it.equals(prayerName, ignoreCase = true) }

      if (sleepCheckArmed) {
        SleepWakeService.captureBaseline(context, prayerEpochMs)
        val awakeIntent = PendingIntent.getBroadcast(
          context,
          3099,
          Intent(context, SleepCheckReceiver::class.java).apply {
            action = SleepCheckReceiver.ACTION_MARK_AWAKE
          },
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "Je suis réveillé", awakeIntent)
      }
    }

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.notify(if (isReminder) 3001 else 3002, builder.build())

    HapticFeedbackHelper.vibratePrayerAlert(context, isReminder)

    PrayerAlarmScheduler.scheduleUpcoming(context.applicationContext, System.currentTimeMillis() + 60_000L)
    try {
      TileService.getUpdater(context.applicationContext).requestUpdate(PrayerTileService::class.java)
    } catch (_: Exception) {
    }
    try {
      ComplicationDataSourceUpdateRequester.create(
        context.applicationContext,
        ComponentName(context.applicationContext, PrayerComplicationService::class.java)
      ).requestUpdateAll()
    } catch (_: Exception) {
    }
  }

  private fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Heures de Prière",
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = "Alertes et rappels des heures de prière"
        enableVibration(true)
      }
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.createNotificationChannel(channel)
    }
  }

  companion object {
    private const val CHANNEL_ID = "prayer_alerts_channel"
  }
}
