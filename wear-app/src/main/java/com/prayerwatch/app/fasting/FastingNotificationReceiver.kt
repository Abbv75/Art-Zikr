package com.prayerwatch.app.fasting

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.R
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.sync.WatchSyncClient
import com.prayerwatch.app.zikr.HapticFeedbackHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FastingNotificationReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val targetDate = intent.getStringExtra(EXTRA_TARGET_DATE) ?: return
    val pendingResult = goAsync()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        when (intent.action) {
          ACTION_EVE_PROMPT -> {
            showEvePromptNotification(context, targetDate)
            FastingAlarmScheduler.scheduleAll(context, System.currentTimeMillis() + 60_000L)
          }
          ACTION_CONFIRM_FAST -> {
            handleConfirmFast(context, targetDate)
          }
          ACTION_SKIP_FAST -> {
            handleSkipFast(context, targetDate)
          }
          ACTION_SNOOZE_FAST -> {
            handleSnoozeFast(context, targetDate)
          }
          ACTION_MILESTONE -> {
            val type = FastingMilestoneType.fromWire(intent.getStringExtra(EXTRA_MILESTONE_TYPE))
            val fajrTime = intent.getStringExtra(EXTRA_FAJR_TIME) ?: "--:--"
            val maghribTime = intent.getStringExtra(EXTRA_MAGHRIB_TIME) ?: "--:--"
            val suhoorMins = intent.getIntExtra(EXTRA_SUHOOR_MINS, 30)
            showMilestoneNotification(context, targetDate, type, fajrTime, maghribTime, suhoorMins)
            FastingAlarmScheduler.scheduleAll(context, System.currentTimeMillis() + 60_000L)
          }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_EVE_PROMPT = "com.prayerwatch.app.fasting.EVE_PROMPT"
    const val ACTION_CONFIRM_FAST = "com.prayerwatch.app.fasting.CONFIRM"
    const val ACTION_SKIP_FAST = "com.prayerwatch.app.fasting.SKIP"
    const val ACTION_SNOOZE_FAST = "com.prayerwatch.app.fasting.SNOOZE"
    const val ACTION_MILESTONE = "com.prayerwatch.app.fasting.MILESTONE"

    const val EXTRA_TARGET_DATE = "extra_target_date"
    const val EXTRA_MILESTONE_TYPE = "extra_milestone_type"
    const val EXTRA_FAJR_TIME = "extra_fajr_time"
    const val EXTRA_MAGHRIB_TIME = "extra_maghrib_time"
    const val EXTRA_SUHOOR_MINS = "extra_suhoor_mins"

    private const val CHANNEL_ID = "fasting_fullscreen_alerts_v2"
    private const val NOTIF_ID_EVE_PROMPT = 3201
    private const val NOTIF_ID_MILESTONE = 3202

    suspend fun handleConfirmFast(context: Context, targetDate: String) {
      FastingAlertStateStore.clear()
      dismissNotification(context, NOTIF_ID_EVE_PROMPT)
      FastingStorage.recordLocalDecision(context, targetDate, STATUS_CONFIRMED)
      WatchSyncClient.sendFastingResponse(context, targetDate, STATUS_CONFIRMED)
      FastingAlarmScheduler.scheduleAll(context)
      HapticFeedbackHelper.vibratePrayerAlert(context, isReminder = true)
    }

    suspend fun handleSkipFast(context: Context, targetDate: String) {
      FastingAlertStateStore.clear()
      dismissNotification(context, NOTIF_ID_EVE_PROMPT)
      FastingStorage.recordLocalDecision(context, targetDate, STATUS_SKIPPED)
      WatchSyncClient.sendFastingResponse(context, targetDate, STATUS_SKIPPED)
      FastingAlarmScheduler.scheduleAll(context)
    }

    fun handleSnoozeFast(context: Context, targetDate: String) {
      FastingAlertStateStore.clear()
      dismissNotification(context, NOTIF_ID_EVE_PROMPT)
      val snoozeMins = FastingStorage.loadConfig(context)?.snoozeMinutes ?: 30
      FastingAlarmScheduler.scheduleSnoozePrompt(context, targetDate, snoozeMins)
    }

    fun dismissMilestone(context: Context) {
      FastingAlertStateStore.clear()
      dismissNotification(context, NOTIF_ID_MILESTONE)
    }

    fun showEvePromptNotification(context: Context, targetDateIso: String) {
      ensureChannel(context)
      val dateLabel = FastingScheduleHelper.formatFrenchDateShort(targetDateIso)
      val daySchedule = WatchStorage.loadPrayerPayload(context)
        ?.days
        ?.firstOrNull { it.date == targetDateIso }
      val fajr = daySchedule?.times?.get("Fajr")
      val maghrib = daySchedule?.times?.get("Maghrib")
      val snoozeMins = FastingStorage.loadConfig(context)?.snoozeMinutes ?: 30

      FastingAlertStateStore.show(
        ActiveFastingAlert.EvePrompt(
          targetDateIso = targetDateIso,
          dateLabel = dateLabel,
          fajrTime = fajr,
          maghribTime = maghrib,
          snoozeMinutes = snoozeMins
        )
      )

      val body = if (fajr != null && maghrib != null) {
        "$dateLabel · Fajr $fajr · Maghrib $maghrib"
      } else {
        "Jeûne prévu pour $dateLabel"
      }

      val confirmIntent = actionPendingIntent(context, 3211, ACTION_CONFIRM_FAST, targetDateIso)
      val skipIntent = actionPendingIntent(context, 3212, ACTION_SKIP_FAST, targetDateIso)
      val snoozeIntent = actionPendingIntent(context, 3213, ACTION_SNOOZE_FAST, targetDateIso)
      val fullScreenPending = buildFullScreenPendingIntent(context, 3210)

      val notif = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_prayer)
        .setContentTitle("Jeûne demain ?")
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setAutoCancel(false)
        .setContentIntent(fullScreenPending)
        .setFullScreenIntent(fullScreenPending, true)
        .addAction(0, "Je jeûne", confirmIntent)
        .addAction(0, "Non", skipIntent)
        .addAction(0, "+$snoozeMins min", snoozeIntent)
        .build()

      wakeScreenAndLaunchFullScreen(context)
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.notify(NOTIF_ID_EVE_PROMPT, notif)
      HapticFeedbackHelper.vibratePrayerAlert(context, isReminder = false)
    }

    private fun showMilestoneNotification(
      context: Context,
      targetDateIso: String,
      type: FastingMilestoneType,
      fajrTime: String,
      maghribTime: String,
      suhoorMins: Int
    ) {
      ensureChannel(context)
      FastingAlertStateStore.show(
        ActiveFastingAlert.Milestone(
          targetDateIso = targetDateIso,
          type = type,
          fajrTime = fajrTime,
          maghribTime = maghribTime,
          suhoorMinutes = suhoorMins
        )
      )

      val (title, body, isReminder) = when (type) {
        FastingMilestoneType.SUHOOR -> Triple(
          "Suhoor · Jeûne dans $suhoorMins min",
          "Fajr à $fajrTime — Pensez à boire et manger avant le début du jeûne",
          true
        )
        FastingMilestoneType.FAJR_START -> Triple(
          "Début du jeûne · Fajr ($fajrTime)",
          "Qu'Allah accepte ton jeûne · Rupture à Maghrib ($maghribTime)",
          false
        )
        FastingMilestoneType.MAGHRIB_IFTAR -> Triple(
          "Rupture du jeûne · Iftar ($maghribTime)",
          "C'est l'heure de rompre le jeûne — Bismillah !",
          false
        )
      }

      val fullScreenPending = buildFullScreenPendingIntent(context, 3220)

      val notif = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_prayer)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setAutoCancel(true)
        .setContentIntent(fullScreenPending)
        .setFullScreenIntent(fullScreenPending, true)
        .build()

      wakeScreenAndLaunchFullScreen(context)
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.notify(NOTIF_ID_MILESTONE, notif)
      HapticFeedbackHelper.vibratePrayerAlert(context, isReminder = isReminder)
    }

    private fun buildFullScreenPendingIntent(context: Context, requestCode: Int): PendingIntent {
      val launchIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_FASTING_ALERT)
      }
      return PendingIntent.getActivity(
        context,
        requestCode,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenAndLaunchFullScreen(context: Context) {
      try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(
          PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
          "PrayerWatch::FastingAlertWake"
        )
        wl.acquire(10_000L)
      } catch (_: Exception) {
      }

      val launchIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_FASTING_ALERT)
      }
      try {
        context.startActivity(launchIntent)
      } catch (_: Exception) {
        // Full-screen notification intent will present it if background activity start is throttled
      }
    }

    private fun actionPendingIntent(
      context: Context,
      requestCode: Int,
      actionName: String,
      targetDateIso: String
    ): PendingIntent {
      val intent = Intent(context, FastingNotificationReceiver::class.java).apply {
        action = actionName
        putExtra(EXTRA_TARGET_DATE, targetDateIso)
      }
      return PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    private fun dismissNotification(context: Context, notifId: Int) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.cancel(notifId)
    }

    private fun ensureChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          "Alertes Jeûne (Plein écran)",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Ouverture plein écran des confirmations de jeûne, Suhoor, Fajr et Maghrib"
          enableVibration(true)
          lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
      }
    }
  }
}
