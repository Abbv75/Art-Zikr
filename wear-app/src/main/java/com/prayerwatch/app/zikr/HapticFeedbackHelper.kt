package com.prayerwatch.app.zikr

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object HapticFeedbackHelper {

  private fun vibrator(context: Context): Vibrator {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
      manager.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
  }

  fun vibrateTap(context: Context) {
    val vib = vibrator(context)
    if (!vib.hasVibrator()) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    } else {
      vib.vibrate(VibrationEffect.createOneShot(25L, 160))
    }
  }

  fun vibrateTargetReached(context: Context) {
    val vib = vibrator(context)
    if (!vib.hasVibrator()) return
    val timings = longArrayOf(0L, 80L, 70L, 150L)
    val amplitudes = intArrayOf(0, 255, 0, 255)
    vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
  }

  fun vibratePrayerAlert(context: Context, isReminder: Boolean) {
    val vib = vibrator(context)
    if (!vib.hasVibrator()) return
    val timings = if (isReminder) {
      longArrayOf(0L, 120L, 100L, 120L)
    } else {
      longArrayOf(0L, 250L, 120L, 250L, 120L, 350L)
    }
    vib.vibrate(VibrationEffect.createWaveform(timings, -1))
  }

  fun startContinuousWakeAlarm(context: Context) {
    val vib = vibrator(context)
    if (!vib.hasVibrator()) return
    val timings = longArrayOf(0L, 500L, 250L, 500L, 450L)
    val amplitudes = intArrayOf(0, 255, 0, 255, 0)
    vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, 0))
  }

  fun stopVibration(context: Context) {
    vibrator(context).cancel()
  }
}
