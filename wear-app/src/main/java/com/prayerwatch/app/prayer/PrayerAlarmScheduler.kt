package com.prayerwatch.app.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.prayerwatch.app.data.WatchStorage

object PrayerAlarmScheduler {
  private const val REQ_CODE_EXACT = 2001
  private const val REQ_CODE_REMINDER = 2002
  private const val REQ_CODE_SLEEP_CHECK = 2003

  const val EXTRA_PRAYER_NAME = "extra_prayer_name"
  const val EXTRA_PRAYER_TIME = "extra_prayer_time"
  const val EXTRA_PRAYER_EPOCH_MS = "extra_prayer_epoch_ms"
  const val EXTRA_IS_REMINDER = "extra_is_reminder"
  const val EXTRA_REMINDER_MINS = "extra_reminder_mins"

  fun scheduleUpcoming(context: Context, nowMs: Long = System.currentTimeMillis()) {
    val payload = WatchStorage.loadPrayerPayload(context) ?: return
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    val next = PrayerScheduleHelper.findNextPrayer(
      days = payload.days,
      nowMs = nowMs,
      includeSunrise = false
    )

    if (next != null) {
      scheduleSingleAlarm(
        context = context,
        alarmManager = alarmManager,
        requestCode = REQ_CODE_EXACT,
        triggerAtMs = next.entry.epochMs,
        prayerName = next.entry.name,
        prayerTime = next.entry.timeLabel,
        prayerEpochMs = next.entry.epochMs,
        isReminder = false,
        reminderMinutes = 0
      )

      val reminderMins = payload.reminderMinutesBefore
      if (reminderMins > 0) {
        val reminderTriggerMs = next.entry.epochMs - reminderMins * 60_000L
        if (reminderTriggerMs > nowMs) {
          scheduleSingleAlarm(
            context = context,
            alarmManager = alarmManager,
            requestCode = REQ_CODE_REMINDER,
            triggerAtMs = reminderTriggerMs,
            prayerName = next.entry.name,
            prayerTime = next.entry.timeLabel,
            prayerEpochMs = next.entry.epochMs,
            isReminder = true,
            reminderMinutes = reminderMins
          )
        }
      }
    }

    scheduleNextSleepCheck(context, alarmManager, payload, nowMs)
  }

  private fun scheduleNextSleepCheck(
    context: Context,
    alarmManager: AlarmManager,
    payload: com.prayerwatch.app.data.PrayerSchedulePayload,
    nowMs: Long
  ) {
    val existingIntent = PendingIntent.getBroadcast(
      context,
      REQ_CODE_SLEEP_CHECK,
      Intent(context, SleepCheckReceiver::class.java),
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    )

    if (!payload.sleepWakeEnabled || payload.sleepWakePrayers.isEmpty()) {
      if (existingIntent != null) alarmManager.cancel(existingIntent)
      return
    }

    val delayMs = payload.sleepWakeDelayMinutes.coerceAtLeast(1) * 60_000L
    val allowed = payload.sleepWakePrayers.map { it.lowercase() }.toSet()

    // Find the earliest sleep-check deadline in the future (can belong to a prayer that just passed!)
    var candidateTriggerMs = Long.MAX_VALUE
    var candidateName = ""
    var candidateTime = ""
    var candidatePrayerEpoch = 0L

    for (day in payload.days) {
      for (entry in day.alertableEntries()) {
        if (!allowed.contains(entry.name.lowercase())) continue
        val triggerMs = entry.epochMs + delayMs
        if (triggerMs > nowMs && triggerMs < candidateTriggerMs) {
          candidateTriggerMs = triggerMs
          candidateName = entry.name
          candidateTime = entry.timeLabel
          candidatePrayerEpoch = entry.epochMs
        }
      }
    }

    if (candidateTriggerMs == Long.MAX_VALUE) {
      if (existingIntent != null) alarmManager.cancel(existingIntent)
      return
    }

    val intent = Intent(context, SleepCheckReceiver::class.java).apply {
      action = SleepCheckReceiver.ACTION_CHECK_SLEEP
      putExtra(EXTRA_PRAYER_NAME, candidateName)
      putExtra(EXTRA_PRAYER_TIME, candidateTime)
      putExtra(EXTRA_PRAYER_EPOCH_MS, candidatePrayerEpoch)
    }

    val pendingIntent = PendingIntent.getBroadcast(
      context,
      REQ_CODE_SLEEP_CHECK,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    scheduleExactCompat(alarmManager, candidateTriggerMs, pendingIntent)
  }

  private fun scheduleSingleAlarm(
    context: Context,
    alarmManager: AlarmManager,
    requestCode: Int,
    triggerAtMs: Long,
    prayerName: String,
    prayerTime: String,
    prayerEpochMs: Long,
    isReminder: Boolean,
    reminderMinutes: Int
  ) {
    val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
      putExtra(EXTRA_PRAYER_NAME, prayerName)
      putExtra(EXTRA_PRAYER_TIME, prayerTime)
      putExtra(EXTRA_PRAYER_EPOCH_MS, prayerEpochMs)
      putExtra(EXTRA_IS_REMINDER, isReminder)
      putExtra(EXTRA_REMINDER_MINS, reminderMinutes)
    }

    val pendingIntent = PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    scheduleExactCompat(alarmManager, triggerAtMs, pendingIntent)
  }

  private fun scheduleExactCompat(
    alarmManager: AlarmManager,
    triggerAtMs: Long,
    pendingIntent: PendingIntent
  ) {
    val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      alarmManager.canScheduleExactAlarms()
    } else {
      true
    }

    if (canScheduleExact) {
      alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
    } else {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
    }
  }
}
