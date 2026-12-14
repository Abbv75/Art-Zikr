package com.prayerwatch.app.zikr

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.R
import com.prayerwatch.app.data.TapSensitivity
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.data.ZikrItem
import com.prayerwatch.app.data.ZikrSessionRecord
import com.prayerwatch.app.sync.WatchSyncClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class ActiveZikrState(
  val sessionActive: Boolean = false,
  val sensorEnabled: Boolean = true,
  val steps: List<ZikrItem> = WatchStorage.defaultZikrItems,
  val currentStepIndex: Int = 0,
  val count: Int = 0,
  val totalCount: Int = 0,
  val isCompleted: Boolean = false,
  val touchTaps: Int = 0,
  val sensorTaps: Int = 0,
  val startedAt: Long = 0L,
  val sensitivity: TapSensitivity = TapSensitivity.MEDIUM,
  val lastSensorPulseAt: Long = 0L
) {
  val currentStep: ZikrItem
    get() = steps.getOrElse(currentStepIndex) { WatchStorage.defaultZikrItems.first() }

  val zikrId: String
    get() = currentStep.id

  val zikrLabel: String
    get() = currentStep.label

  val zikrArabic: String
    get() = currentStep.arabic

  val target: Int
    get() = currentStep.defaultTarget

  val completedCycles: Int
    get() = if (isCompleted) steps.size else currentStepIndex

  fun withRecordedTap(fromSensor: Boolean, nowMs: Long = System.currentTimeMillis()): Pair<ActiveZikrState, Boolean> {
    if (isCompleted) return this to false

    val stepTarget = target
    val rawNext = count + 1
    val stepFinished = stepTarget > 0 && rawNext >= stepTarget
    val nextTotal = totalCount + 1

    if (!stepFinished) {
      return copy(
        count = rawNext,
        totalCount = nextTotal,
        startedAt = if (startedAt > 0L) startedAt else nowMs,
        touchTaps = touchTaps + if (fromSensor) 0 else 1,
        sensorTaps = sensorTaps + if (fromSensor) 1 else 0,
        lastSensorPulseAt = if (fromSensor) nowMs else lastSensorPulseAt
      ) to false
    }

    val hasNextStep = currentStepIndex + 1 < steps.size
    return copy(
      currentStepIndex = if (hasNextStep) currentStepIndex + 1 else currentStepIndex,
      count = 0,
      totalCount = nextTotal,
      isCompleted = !hasNextStep,
      sessionActive = if (!hasNextStep) false else sessionActive,
      startedAt = if (startedAt > 0L) startedAt else nowMs,
      touchTaps = touchTaps + if (fromSensor) 0 else 1,
      sensorTaps = sensorTaps + if (fromSensor) 1 else 0,
      lastSensorPulseAt = if (fromSensor) nowMs else lastSensorPulseAt
    ) to true
  }

  fun resetKeepingSteps(): ActiveZikrState = copy(
    currentStepIndex = 0,
    count = 0,
    totalCount = 0,
    isCompleted = false,
    touchTaps = 0,
    sensorTaps = 0,
    startedAt = if (sessionActive) System.currentTimeMillis() else 0L
  )
}

class ZikrSessionService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var sensorController: FingerTapSensorController? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var lastTouchTapMs = 0L

  override fun onCreate() {
    super.onCreate()
    ensureChannel()
    val config = WatchStorage.loadZikrConfig(this)
    _state.value = _state.value.copy(
      steps = config.items,
      sensitivity = config.tapSensitivity
    )

    sensorController = FingerTapSensorController(this, config.tapSensitivity) {
      incrementCount(fromSensor = true)
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START_SESSION -> startSession()
      ACTION_STOP_AND_SAVE -> stopAndSaveSession(keepCompletedScreen = false)
      ACTION_DISMISS_COMPLETED -> dismissCompletedScreen()
      ACTION_TOUCH_TAP -> {
        val now = System.currentTimeMillis()
        if (now - lastTouchTapMs >= 160L) {
          lastTouchTapMs = now
          incrementCount(fromSensor = false)
        }
      }
      ACTION_TOGGLE_SENSOR -> toggleSensor()
      ACTION_SET_SENSITIVITY -> {
        val raw = intent.getStringExtra(EXTRA_SENSITIVITY)
        val sens = TapSensitivity.fromWire(raw)
        WatchStorage.saveSensitivityOverride(this, sens)
        sensorController?.setSensitivity(sens)
        _state.value = _state.value.copy(sensitivity = sens)
      }
      ACTION_SELECT_ZIKR -> {
        val id = intent.getStringExtra(EXTRA_ZIKR_ID) ?: return START_STICKY
        val idx = _state.value.steps.indexOfFirst { it.id == id }
        if (idx >= 0) {
          _state.value = _state.value.copy(
            currentStepIndex = idx,
            count = 0,
            isCompleted = false
          )
          if (_state.value.sessionActive) updateNotification()
        }
      }
      ACTION_RESET -> {
        _state.value = _state.value.resetKeepingSteps()
        if (_state.value.sessionActive && _state.value.sensorEnabled) {
          sensorController?.start()
        }
        if (_state.value.sessionActive) updateNotification()
      }
      ACTION_RELOAD_CONFIG -> reloadConfig()
    }
    return START_STICKY
  }

  private fun reloadConfig() {
    val config = WatchStorage.loadZikrConfig(this)
    val current = _state.value
    sensorController?.setSensitivity(config.tapSensitivity)
    if (!current.sessionActive && current.totalCount == 0) {
      _state.value = current.copy(
        steps = config.items,
        currentStepIndex = 0,
        count = 0,
        isCompleted = false,
        sensitivity = config.tapSensitivity
      )
    } else {
      _state.value = current.copy(
        steps = config.items,
        currentStepIndex = current.currentStepIndex.coerceAtMost((config.items.size - 1).coerceAtLeast(0)),
        sensitivity = config.tapSensitivity
      )
    }
  }

  private fun startSession() {
    val current = _state.value
    if (current.isCompleted) {
      _state.value = current.resetKeepingSteps()
    }
    if (!_state.value.sessionActive) {
      _state.value = _state.value.copy(
        sessionActive = true,
        startedAt = if (_state.value.startedAt > 0L) _state.value.startedAt else System.currentTimeMillis()
      )
      acquireWakeLock()
      if (_state.value.sensorEnabled) {
        sensorController?.start()
      }
    }
    startForeground(NOTIFICATION_ID, buildNotification())
  }

  private fun toggleSensor() {
    val nextEnabled = !_state.value.sensorEnabled
    _state.value = _state.value.copy(sensorEnabled = nextEnabled)
    if (_state.value.sessionActive && !_state.value.isCompleted) {
      if (nextEnabled) {
        sensorController?.start()
      } else {
        sensorController?.stop()
      }
    }
  }

  private fun incrementCount(fromSensor: Boolean) {
    val current = _state.value
    if (current.isCompleted) return

    WatchStorage.markUserAwake(this)
    val (nextState, stepFinished) = current.withRecordedTap(fromSensor)
    _state.value = nextState

    val suppressMs = when {
      nextState.isCompleted || stepFinished -> 750L
      !fromSensor -> 550L
      else -> 380L
    }
    sensorController?.suppressFor(suppressMs)

    if (nextState.isCompleted) {
      HapticFeedbackHelper.vibratePrayerAlert(this, isReminder = false)
      stopAndSaveSession(keepCompletedScreen = true)
      return
    }

    if (stepFinished) {
      HapticFeedbackHelper.vibrateTargetReached(this)
    } else {
      HapticFeedbackHelper.vibrateTap(this)
    }

    if (nextState.sessionActive) {
      updateNotification()
    }
  }

  private fun stopAndSaveSession(keepCompletedScreen: Boolean) {
    val current = _state.value
    sensorController?.stop()
    releaseWakeLock()

    if (current.totalCount > 0) {
      val source = when {
        current.sensorTaps > 0 && current.touchTaps > 0 -> "mixed"
        current.sensorTaps > 0 -> "sensor"
        else -> "touch"
      }
      val sessionLabel = if (current.steps.size > 1) {
        "Cycle Zikiri (${current.steps.joinToString("/") { it.defaultTarget.toString() }})"
      } else {
        current.zikrLabel
      }
      val record = ZikrSessionRecord(
        id = UUID.randomUUID().toString(),
        zikrId = current.zikrId,
        zikrLabel = sessionLabel,
        count = current.totalCount,
        target = current.steps.sumOf { it.defaultTarget },
        source = source,
        startedAt = if (current.startedAt > 0L) current.startedAt else System.currentTimeMillis(),
        endedAt = System.currentTimeMillis()
      )
      serviceScope.launch {
        WatchSyncClient.sendZikrSession(applicationContext, record)
      }
    }

    if (keepCompletedScreen) {
      _state.value = current.copy(sessionActive = false)
      stopForeground(STOP_FOREGROUND_REMOVE)
    } else {
      _state.value = current.copy(
        sessionActive = false,
        currentStepIndex = 0,
        count = 0,
        totalCount = 0,
        isCompleted = false,
        touchTaps = 0,
        sensorTaps = 0,
        startedAt = 0L
      )
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
    }
  }

  private fun dismissCompletedScreen() {
    sensorController?.stop()
    releaseWakeLock()
    _state.value = _state.value.copy(
      sessionActive = false,
      currentStepIndex = 0,
      count = 0,
      totalCount = 0,
      isCompleted = false,
      touchTaps = 0,
      sensorTaps = 0,
      startedAt = 0L
    )
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun buildNotification() = run {
    val openIntent = PendingIntent.getActivity(
      this,
      20,
      Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_ZIKR),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val s = _state.value
    val statusText = if (s.target > 0) {
      "${s.zikrLabel}: ${s.count}/${s.target} (Total ${s.totalCount})"
    } else {
      "${s.zikrLabel}: ${s.totalCount}"
    }

    val builder = NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_prayer)
      .setContentTitle("Session Zikiri active")
      .setContentText(statusText)
      .setOngoing(true)
      .setCategory(NotificationCompat.CATEGORY_WORKOUT)
      .setContentIntent(openIntent)

    val ongoingActivity = OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
      .setStaticIcon(R.drawable.ic_prayer)
      .setTouchIntent(openIntent)
      .setStatus(Status.Builder().addTemplate(statusText).build())
      .build()
    ongoingActivity.apply(applicationContext)

    builder.build()
  }

  private fun updateNotification() {
    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.notify(NOTIFICATION_ID, buildNotification())
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PrayerWatch::ZikrSessionWakeLock")
      .apply { acquire(30 * 60 * 1000L) }
  }

  private fun releaseWakeLock() {
    if (wakeLock?.isHeld == true) {
      wakeLock?.release()
    }
    wakeLock = null
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Session Zikiri",
        NotificationManager.IMPORTANCE_LOW
      )
      val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.createNotificationChannel(channel)
    }
  }

  override fun onDestroy() {
    sensorController?.stop()
    releaseWakeLock()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    private const val CHANNEL_ID = "zikr_session_channel"
    private const val NOTIFICATION_ID = 4001

    const val ACTION_START_SESSION = "com.prayerwatch.app.zikr.START_SESSION"
    const val ACTION_STOP_AND_SAVE = "com.prayerwatch.app.zikr.STOP_AND_SAVE"
    const val ACTION_DISMISS_COMPLETED = "com.prayerwatch.app.zikr.DISMISS_COMPLETED"
    const val ACTION_TOUCH_TAP = "com.prayerwatch.app.zikr.TOUCH_TAP"
    const val ACTION_TOGGLE_SENSOR = "com.prayerwatch.app.zikr.TOGGLE_SENSOR"
    const val ACTION_SET_SENSITIVITY = "com.prayerwatch.app.zikr.SET_SENSITIVITY"
    const val ACTION_SELECT_ZIKR = "com.prayerwatch.app.zikr.SELECT_ZIKR"
    const val ACTION_RESET = "com.prayerwatch.app.zikr.RESET"
    const val ACTION_RELOAD_CONFIG = "com.prayerwatch.app.zikr.RELOAD_CONFIG"

    const val EXTRA_SENSITIVITY = "extra_sensitivity"
    const val EXTRA_ZIKR_ID = "extra_zikr_id"

    private val _state = MutableStateFlow(ActiveZikrState())
    val state: StateFlow<ActiveZikrState> = _state.asStateFlow()

    fun sendAction(context: Context, action: String, extras: Intent.() -> Unit = {}) {
      val intent = Intent(context, ZikrSessionService::class.java).apply {
        this.action = action
        extras()
      }
      if (action == ACTION_START_SESSION && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }
  }
}
