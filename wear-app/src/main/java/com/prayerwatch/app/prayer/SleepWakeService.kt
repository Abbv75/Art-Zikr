package com.prayerwatch.app.prayer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.R
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.zikr.HapticFeedbackHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class WakeAlarmState(
  val ringing: Boolean = false,
  val prayerName: String = "",
  val prayerTime: String = ""
)

class SleepWakeService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var evaluationJob: Job? = null
  private var autoStopJob: Job? = null
  private var mediaPlayer: MediaPlayer? = null
  private var wakeLock: PowerManager.WakeLock? = null

  override fun onCreate() {
    super.onCreate()
    ensureChannels()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    // Satisfy startForegroundService() contract synchronously before async/early exits
    try {
      startForeground(MONITOR_NOTIFICATION_ID, buildMonitorNotification("Vérification éveil…"))
    } catch (_: Exception) {
    }
    when (intent?.action) {
      ACTION_CAPTURE_BASELINE -> {
        val prayerEpochMs = intent.getLongExtra(EXTRA_PRAYER_EPOCH_MS, System.currentTimeMillis())
        captureStepBaseline(prayerEpochMs)
      }
      ACTION_EVALUATE_SLEEP -> {
        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Fajr"
        val prayerTime = intent.getStringExtra(EXTRA_PRAYER_TIME) ?: ""
        val prayerEpochMs = intent.getLongExtra(EXTRA_PRAYER_EPOCH_MS, 0L)
        startSleepEvaluation(prayerName, prayerTime, prayerEpochMs)
      }
      ACTION_DISMISS_ALARM -> {
        WatchStorage.markUserAwake(this)
        stopAlarmAndSelf()
      }
    }
    return START_NOT_STICKY
  }

  private fun captureStepBaseline(prayerEpochMs: Long) {
    startForeground(MONITOR_NOTIFICATION_ID, buildMonitorNotification("Préparation suivi sommeil…"))
    acquireWakeLock(10_000L)
    serviceScope.launch {
      val steps = readCurrentStepCount(timeoutMs = 2500L)
      WatchStorage.saveSleepBaseline(applicationContext, prayerEpochMs, steps)
      if (!_alarmState.value.ringing && evaluationJob?.isActive != true) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        releaseWakeLock()
        stopSelf()
      }
    }
  }

  private fun startSleepEvaluation(prayerName: String, prayerTime: String, prayerEpochMs: Long) {
    if (_alarmState.value.ringing) return

    startForeground(MONITOR_NOTIFICATION_ID, buildMonitorNotification("Vérification éveil ($prayerName)…"))

    val lastAwake = WatchStorage.getLastAwakeAt(this)
    if (prayerEpochMs > 0L && lastAwake >= prayerEpochMs) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return
    }

    acquireWakeLock(150_000L)

    evaluationJob?.cancel()
    evaluationJob = serviceScope.launch {
      val baselineSteps = WatchStorage.loadSleepBaselineSteps(applicationContext, prayerEpochMs)
      val currentSteps = readCurrentStepCount(timeoutMs = 2000L)
      val stepsDelta = if (baselineSteps != null && currentSteps != null) {
        (currentSteps - baselineSteps).coerceAtLeast(0)
      } else {
        null
      }

      if (stepsDelta != null && stepsDelta >= 12) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        releaseWakeLock()
        stopSelf()
        return@launch
      }

      val (activeRatio, meanAccel) = sampleWristMotion(durationMs = 8000L)
      val updatedAwake = WatchStorage.getLastAwakeAt(applicationContext) >= prayerEpochMs
      val result = SleepMotionClassifier.evaluate(
        markedAwakeAfterPrayer = updatedAwake,
        stepsDeltaSincePrayer = stepsDelta,
        activeAccelRatio = activeRatio,
        meanLinearAccel = meanAccel
      )

      if (result == SleepEvaluation.SLEEPING) {
        triggerWakeAlarm(prayerName, prayerTime)
      } else {
        stopForeground(STOP_FOREGROUND_REMOVE)
        releaseWakeLock()
        stopSelf()
      }
    }
  }

  private suspend fun readCurrentStepCount(timeoutMs: Long): Int? {
    val hasPerm = ContextCompat.checkSelfPermission(
      this,
      Manifest.permission.ACTIVITY_RECOGNITION
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasPerm) return null

    val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val stepSensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null

    var latestSteps: Int? = null
    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        latestSteps = event.values.firstOrNull()?.toInt()
      }
      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    sm.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
    val started = System.currentTimeMillis()
    while (latestSteps == null && (System.currentTimeMillis() - started) < timeoutMs) {
      delay(150L)
    }
    sm.unregisterListener(listener)
    return latestSteps
  }

  private suspend fun sampleWristMotion(durationMs: Long): Pair<Float, Float> {
    val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val linearSensor = sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) ?: return 0f to 0f

    var totalSamples = 0
    var activeSamples = 0
    var sumMag = 0f

    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        val mag = sqrt(ax * ax + ay * ay + az * az)
        totalSamples++
        sumMag += mag
        if (mag >= 0.9f) activeSamples++
      }
      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    sm.registerListener(listener, linearSensor, SensorManager.SENSOR_DELAY_NORMAL)
    delay(durationMs)
    sm.unregisterListener(listener)

    if (totalSamples == 0) return 0f to 0f
    return (activeSamples.toFloat() / totalSamples.toFloat()) to (sumMag / totalSamples.toFloat())
  }

  private fun triggerWakeAlarm(prayerName: String, prayerTime: String) {
    _alarmState.value = WakeAlarmState(ringing = true, prayerName = prayerName, prayerTime = prayerTime)
    startAlarmRingtone()
    HapticFeedbackHelper.startContinuousWakeAlarm(this)
    startForeground(ALARM_NOTIFICATION_ID, buildAlarmNotification(prayerName, prayerTime))

    val launchIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_WAKE_ALARM)
    }
    try {
      startActivity(launchIntent)
    } catch (_: Exception) {
      // Full-screen notification handles lock-screen presentation if activity start is restricted.
    }

    autoStopJob?.cancel()
    autoStopJob = serviceScope.launch {
      delay(120_000L)
      stopAlarmAndSelf()
    }
  }

  private fun startAlarmRingtone() {
    stopAlarmRingtone()
    val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
      ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
      ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
      ?: return

    try {
      mediaPlayer = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        setDataSource(applicationContext, alarmUri)
        isLooping = true
        setVolume(1.0f, 1.0f)
        prepare()
        start()
      }
    } catch (_: Exception) {
      mediaPlayer = null
    }
  }

  private fun stopAlarmRingtone() {
    try {
      mediaPlayer?.stop()
    } catch (_: Exception) {
    }
    try {
      mediaPlayer?.release()
    } catch (_: Exception) {
    }
    mediaPlayer = null
  }

  private fun stopAlarmAndSelf() {
    evaluationJob?.cancel()
    autoStopJob?.cancel()
    stopAlarmRingtone()
    HapticFeedbackHelper.stopVibration(this)
    _alarmState.value = WakeAlarmState(ringing = false)
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancel(ALARM_NOTIFICATION_ID)
    stopForeground(STOP_FOREGROUND_REMOVE)
    releaseWakeLock()
    stopSelf()
  }

  private fun buildMonitorNotification(text: String) =
    NotificationCompat.Builder(this, MONITOR_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_prayer)
      .setContentTitle("Prières & Zikiri")
      .setContentText(text)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setOngoing(true)
      .build()

  private fun buildAlarmNotification(prayerName: String, prayerTime: String) = run {
    val fullScreenIntent = PendingIntent.getActivity(
      this,
      4101,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_WAKE_ALARM)
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val dismissIntent = PendingIntent.getService(
      this,
      4102,
      Intent(this, SleepWakeService::class.java).apply { action = ACTION_DISMISS_ALARM },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_prayer)
      .setContentTitle("Réveil : $prayerName ($prayerTime)")
      .setContentText("Il est temps de se lever pour la prière")
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setFullScreenIntent(fullScreenIntent, true)
      .setOngoing(true)
      .addAction(0, "Je suis réveillé", dismissIntent)
      .build()
  }

  private fun acquireWakeLock(timeoutMs: Long) {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PrayerWatch::SleepWakeLock")
      .apply { acquire(timeoutMs) }
  }

  private fun releaseWakeLock() {
    if (wakeLock?.isHeld == true) wakeLock?.release()
    wakeLock = null
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(
        NotificationChannel(MONITOR_CHANNEL_ID, "Suivi réveil prière", NotificationManager.IMPORTANCE_LOW)
      )
      nm.createNotificationChannel(
        NotificationChannel(ALARM_CHANNEL_ID, "Alarme réveil prière", NotificationManager.IMPORTANCE_HIGH).apply {
          description = "Sonnerie de réveil si endormi après l'heure de prière"
          enableVibration(true)
        }
      )
    }
  }

  override fun onDestroy() {
    evaluationJob?.cancel()
    autoStopJob?.cancel()
    stopAlarmRingtone()
    HapticFeedbackHelper.stopVibration(this)
    releaseWakeLock()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    private const val MONITOR_CHANNEL_ID = "sleep_monitor_channel"
    private const val ALARM_CHANNEL_ID = "sleep_wake_alarm_channel"
    private const val MONITOR_NOTIFICATION_ID = 5001
    private const val ALARM_NOTIFICATION_ID = 5002

    const val ACTION_CAPTURE_BASELINE = "com.prayerwatch.app.prayer.CAPTURE_BASELINE"
    const val ACTION_EVALUATE_SLEEP = "com.prayerwatch.app.prayer.EVALUATE_SLEEP"
    const val ACTION_DISMISS_ALARM = "com.prayerwatch.app.prayer.DISMISS_ALARM"

    const val EXTRA_PRAYER_NAME = "extra_prayer_name"
    const val EXTRA_PRAYER_TIME = "extra_prayer_time"
    const val EXTRA_PRAYER_EPOCH_MS = "extra_prayer_epoch_ms"

    private val _alarmState = MutableStateFlow(WakeAlarmState())
    val alarmState: StateFlow<WakeAlarmState> = _alarmState.asStateFlow()

    fun captureBaseline(context: Context, prayerEpochMs: Long) {
      val intent = Intent(context, SleepWakeService::class.java).apply {
        action = ACTION_CAPTURE_BASELINE
        putExtra(EXTRA_PRAYER_EPOCH_MS, prayerEpochMs)
      }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Exception) {
      }
    }

    fun evaluateSleep(context: Context, prayerName: String, prayerTime: String, prayerEpochMs: Long) {
      val intent = Intent(context, SleepWakeService::class.java).apply {
        action = ACTION_EVALUATE_SLEEP
        putExtra(EXTRA_PRAYER_NAME, prayerName)
        putExtra(EXTRA_PRAYER_TIME, prayerTime)
        putExtra(EXTRA_PRAYER_EPOCH_MS, prayerEpochMs)
      }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Exception) {
      }
    }

    fun dismissAlarm(context: Context) {
      val intent = Intent(context, SleepWakeService::class.java).apply {
        action = ACTION_DISMISS_ALARM
      }
      try {
        context.startService(intent)
      } catch (_: Exception) {
      }
    }
  }
}
