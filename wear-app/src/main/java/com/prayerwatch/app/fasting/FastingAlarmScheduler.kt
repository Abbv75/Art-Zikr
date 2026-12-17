package com.prayerwatch.app.fasting

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.prayerwatch.app.data.WatchStorage

object FastingAlarmScheduler {
  private const val REQ_CODE_EVE_PROMPT = 2101
  private const val REQ_CODE_SNOOZE_PROMPT = 2102
  private const val REQ_CODE_MILESTONE = 2103

  fun scheduleAll(context: Context, nowMs: Long = System.currentTimeMillis()) {
    val config = FastingStorage.loadConfig(context)
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    if (config == null) {
      cancelPending(context, alarmManager, REQ_CODE_EVE_PROMPT, FastingNotificationReceiver.ACTION_EVE_PROMPT)
      cancelPending(context, alarmManager, REQ_CODE_MILESTONE, FastingNotificationReceiver.ACTION_MILESTONE)
      return
    }

    val localDecisions = FastingStorage.loadLocalDecisions(context)

    // 1. Schedule next Eve Confirmation Prompt (day before a PLANNED fasting day)
    val nextPrompt = FastingScheduleHelper.findNextEvePrompt(
      config = config,
      localWatchDecisions = localDecisions,
      nowMs = nowMs
    )
    if (nextPrompt != null) {
      val intent = Intent(context, FastingNotificationReceiver::class.java).apply {
        action = FastingNotificationReceiver.ACTION_EVE_PROMPT
        putExtra(FastingNotificationReceiver.EXTRA_TARGET_DATE, nextPrompt.targetDateIso)
      }
      val pi = PendingIntent.getBroadcast(
        context,
        REQ_CODE_EVE_PROMPT,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
      scheduleExactCompat(alarmManager, nextPrompt.triggerAtMs, pi)
    } else {
      cancelPending(context, alarmManager, REQ_CODE_EVE_PROMPT, FastingNotificationReceiver.ACTION_EVE_PROMPT)
    }

    // 2. Schedule next Fasting Milestone (Suhoor / Fajr start / Maghrib Iftar) for CONFIRMED days
    val prayerDays = WatchStorage.loadPrayerPayload(context)?.days ?: emptyList()
    val nextMilestone = FastingScheduleHelper.findNextFastingMilestone(
      config = config,
      prayerDays = prayerDays,
      localWatchDecisions = localDecisions,
      nowMs = nowMs
    )
    if (nextMilestone != null) {
      val intent = Intent(context, FastingNotificationReceiver::class.java).apply {
        action = FastingNotificationReceiver.ACTION_MILESTONE
        putExtra(FastingNotificationReceiver.EXTRA_TARGET_DATE, nextMilestone.targetDateIso)
        putExtra(FastingNotificationReceiver.EXTRA_MILESTONE_TYPE, nextMilestone.type.wire)
        putExtra(FastingNotificationReceiver.EXTRA_FAJR_TIME, nextMilestone.fajrTimeLabel)
        putExtra(FastingNotificationReceiver.EXTRA_MAGHRIB_TIME, nextMilestone.maghribTimeLabel)
        putExtra(FastingNotificationReceiver.EXTRA_SUHOOR_MINS, nextMilestone.suhoorMinutes)
      }
      val pi = PendingIntent.getBroadcast(
        context,
        REQ_CODE_MILESTONE,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
      scheduleExactCompat(alarmManager, nextMilestone.triggerAtMs, pi)
    } else {
      cancelPending(context, alarmManager, REQ_CODE_MILESTONE, FastingNotificationReceiver.ACTION_MILESTONE)
    }
  }

  fun scheduleSnoozePrompt(
    context: Context,
    targetDateIso: String,
    snoozeMinutes: Int,
    nowMs: Long = System.currentTimeMillis()
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val triggerAtMs = nowMs + snoozeMinutes.coerceIn(5, 180) * 60_000L
    val intent = Intent(context, FastingNotificationReceiver::class.java).apply {
      action = FastingNotificationReceiver.ACTION_EVE_PROMPT
      putExtra(FastingNotificationReceiver.EXTRA_TARGET_DATE, targetDateIso)
    }
    val pi = PendingIntent.getBroadcast(
      context,
      REQ_CODE_SNOOZE_PROMPT,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    scheduleExactCompat(alarmManager, triggerAtMs, pi)
  }

  private fun cancelPending(
    context: Context,
    alarmManager: AlarmManager,
    requestCode: Int,
    actionName: String
  ) {
    val pi = PendingIntent.getBroadcast(
      context,
      requestCode,
      Intent(context, FastingNotificationReceiver::class.java).apply { action = actionName },
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    )
    if (pi != null) alarmManager.cancel(pi)
  }

  private fun scheduleExactCompat(
    alarmManager: AlarmManager,
    triggerAtMs: Long,
    pendingIntent: PendingIntent
  ) {
    val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      alarmManager.canScheduleExactAlarms()
    } else {
      true
    }
    if (canExact) {
      alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
    } else {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
    }
  }
}
