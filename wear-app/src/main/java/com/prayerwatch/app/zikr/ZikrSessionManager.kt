package com.prayerwatch.app.zikr

import android.content.Context
import com.prayerwatch.app.data.TapSensitivity
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.data.ZikrItem
import com.prayerwatch.app.data.ZikrSessionRecord
import com.prayerwatch.app.sync.WatchSyncClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
  val sensitivity: Int = TapSensitivity.MEDIUM,
  val lastSensorPulseAt: Long = 0L,
  val testModeActive: Boolean = false,
  val testTapCount: Int = 0,
  val lastTestTapAt: Long = 0L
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

enum class WatchForegroundMode {
  HIDDEN,
  PRAYERS,
  ZIKR_COUNTER,
  ZIKR_SETTINGS
}

/**
 * Foreground-only Zikr & multi-tap gesture controller.
 * Sensor detection runs strictly while the watch UI is in foreground (FLAG_KEEP_SCREEN_ON).
 */
object ZikrSessionManager {
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var appContext: Context? = null
  private var sensorController: FingerTapSensorController? = null
  private val gestureTracker = MultiTapGestureTracker(maxGapMs = 750L)
  private var currentMode: WatchForegroundMode = WatchForegroundMode.HIDDEN
  private var onNavigateToZikr: (() -> Unit)? = null
  private var onNavigateToPrayers: (() -> Unit)? = null
  private var lastTouchTapMs = 0L

  private val _state = MutableStateFlow(ActiveZikrState())
  val state: StateFlow<ActiveZikrState> = _state.asStateFlow()

  private val isForegroundVisible: Boolean
    get() = currentMode != WatchForegroundMode.HIDDEN

  @Synchronized
  private fun ensureInitialized(context: Context): Context {
    val ctx = appContext ?: context.applicationContext.also { appCtx ->
      appContext = appCtx
      val config = WatchStorage.loadZikrConfig(appCtx)
      _state.value = _state.value.copy(
        steps = config.items,
        sensitivity = config.tapSensitivity
      )
      sensorController = FingerTapSensorController(appCtx, config.tapSensitivity) {
        handleSensorTap(appCtx)
      }
    }
    return ctx
  }

  @Synchronized
  fun bindNavigationCallbacks(
    openZikr: () -> Unit,
    openPrayers: () -> Unit
  ) {
    onNavigateToZikr = openZikr
    onNavigateToPrayers = openPrayers
  }

  @Synchronized
  fun setForegroundMode(context: Context, mode: WatchForegroundMode) {
    val ctx = ensureInitialized(context)
    val modeChanged = currentMode != mode
    currentMode = mode
    if (modeChanged) {
      gestureTracker.reset()
    }

    if (mode == WatchForegroundMode.HIDDEN) {
      sensorController?.stop()
      if (_state.value.sessionActive || _state.value.testModeActive) {
        _state.value = _state.value.copy(
          sessionActive = false,
          testModeActive = false,
          testTapCount = 0
        )
      }
      return
    }

    val isSettingsTest = mode == WatchForegroundMode.ZIKR_SETTINGS && !_state.value.isCompleted
    _state.value = _state.value.copy(
      testModeActive = isSettingsTest,
      testTapCount = if (isSettingsTest) _state.value.testTapCount else 0
    )
    if (modeChanged && mode == WatchForegroundMode.ZIKR_COUNTER) {
      // Suppress brief rebound when entering Zikiri via double-tap from Home.
      sensorController?.suppressFor(550L)
    }
    syncSensorState(ctx)
  }

  @Synchronized
  fun resetTestCounter() {
    _state.value = _state.value.copy(testTapCount = 0, lastTestTapAt = 0L)
  }

  @Synchronized
  fun reloadConfig(context: Context) {
    val ctx = ensureInitialized(context)
    val config = WatchStorage.loadZikrConfig(ctx)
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

  @Synchronized
  fun startSession(context: Context) {
    val ctx = ensureInitialized(context)
    if (!isForegroundVisible) return
    val current = _state.value
    if (current.isCompleted) {
      _state.value = current.resetKeepingSteps()
    }
    if (!_state.value.sessionActive) {
      _state.value = _state.value.copy(
        sessionActive = true,
        startedAt = if (_state.value.startedAt > 0L) _state.value.startedAt else System.currentTimeMillis()
      )
    }
    gestureTracker.reset()
    syncSensorState(ctx)
  }

  @Synchronized
  fun recordTouchTap(context: Context) {
    val ctx = ensureInitialized(context)
    if (currentMode != WatchForegroundMode.ZIKR_COUNTER) return
    val now = System.currentTimeMillis()
    if (now - lastTouchTapMs >= 160L) {
      lastTouchTapMs = now
      incrementCount(ctx, fromSensor = false)
    }
  }

  @Synchronized
  fun toggleSensor(context: Context) {
    val ctx = ensureInitialized(context)
    val nextEnabled = !_state.value.sensorEnabled
    _state.value = _state.value.copy(sensorEnabled = nextEnabled)
    syncSensorState(ctx)
  }

  @Synchronized
  fun setSensitivity(context: Context, sensitivityLevel: Int) {
    val ctx = ensureInitialized(context)
    val clamped = TapSensitivity.clamp(sensitivityLevel)
    WatchStorage.saveSensitivityOverride(ctx, clamped)
    sensorController?.setSensitivity(clamped)
    _state.value = _state.value.copy(sensitivity = clamped)
  }

  @Synchronized
  fun selectZikr(context: Context, zikrId: String) {
    ensureInitialized(context)
    val idx = _state.value.steps.indexOfFirst { it.id == zikrId }
    if (idx >= 0) {
      _state.value = _state.value.copy(
        currentStepIndex = idx,
        count = 0,
        isCompleted = false
      )
    }
  }

  @Synchronized
  fun reset(context: Context) {
    val ctx = ensureInitialized(context)
    _state.value = _state.value.resetKeepingSteps()
    syncSensorState(ctx)
  }

  @Synchronized
  fun stopAndSave(context: Context) {
    val ctx = ensureInitialized(context)
    stopAndSaveSession(ctx, keepCompletedScreen = false)
  }

  @Synchronized
  fun dismissCompleted(context: Context) {
    val ctx = ensureInitialized(context)
    gestureTracker.reset()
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
    syncSensorState(ctx)
  }

  private fun syncSensorState(context: Context) {
    val s = _state.value
    if (!isForegroundVisible || !s.sensorEnabled) {
      sensorController?.stop()
      return
    }
    // Single-tap counting & settings live-test use 350ms debounce; double/triple tap gestures use 200ms.
    val singleTapActive = (currentMode == WatchForegroundMode.ZIKR_COUNTER && s.sessionActive && !s.isCompleted) ||
      (currentMode == WatchForegroundMode.ZIKR_SETTINGS && !s.isCompleted)
    sensorController?.setMinDebounceMs(if (singleTapActive) 350L else 200L)
    sensorController?.start()
  }

  @Synchronized
  private fun handleSensorTap(context: Context) {
    if (!isForegroundVisible) return
    val current = _state.value
    val now = System.currentTimeMillis()

    when (currentMode) {
      WatchForegroundMode.HIDDEN -> Unit

      WatchForegroundMode.PRAYERS -> {
        // Double tap on Home -> open Zikiri Meter
        if (gestureTracker.registerTap(now, requiredTaps = 2)) {
          HapticFeedbackHelper.vibrateTap(context)
          sensorController?.suppressFor(600L)
          onNavigateToZikr?.invoke()
        }
      }

      WatchForegroundMode.ZIKR_SETTINGS -> {
        if (current.isCompleted) {
          if (gestureTracker.registerTap(now, requiredTaps = 2)) {
            HapticFeedbackHelper.vibrateTap(context)
            sensorController?.suppressFor(600L)
            dismissCompleted(context)
            onNavigateToPrayers?.invoke()
          }
        } else {
          incrementCount(context, fromSensor = true)
        }
      }

      WatchForegroundMode.ZIKR_COUNTER -> {
        when {
          current.isCompleted -> {
            // Double tap on Congratulations screen -> validate & return to Home
            if (gestureTracker.registerTap(now, requiredTaps = 2)) {
              HapticFeedbackHelper.vibrateTap(context)
              sensorController?.suppressFor(600L)
              dismissCompleted(context)
              onNavigateToPrayers?.invoke()
            }
          }
          !current.sessionActive -> {
            // Triple tap before counting -> start Zikiri session
            if (gestureTracker.registerTap(now, requiredTaps = 3)) {
              HapticFeedbackHelper.vibrateTargetReached(context)
              sensorController?.suppressFor(650L)
              startSession(context)
            }
          }
          else -> incrementCount(context, fromSensor = true)
        }
      }
    }
  }

  private fun incrementCount(context: Context, fromSensor: Boolean) {
    if (!isForegroundVisible) return
    val current = _state.value

    // Live test mode in Zikr Settings: flash + vibrate without touching real Zikr progress.
    if (current.testModeActive) {
      if (!fromSensor) return
      val now = System.currentTimeMillis()
      _state.value = current.copy(
        testTapCount = current.testTapCount + 1,
        lastTestTapAt = now
      )
      sensorController?.suppressFor(380L)
      HapticFeedbackHelper.vibrateTap(context)
      return
    }

    if (current.isCompleted) return

    WatchStorage.markUserAwake(context)
    val (nextState, stepFinished) = current.withRecordedTap(fromSensor)
    _state.value = nextState

    val suppressMs = when {
      nextState.isCompleted || stepFinished -> 750L
      !fromSensor -> 550L
      else -> 380L
    }
    sensorController?.suppressFor(suppressMs)

    if (nextState.isCompleted) {
      gestureTracker.reset()
      HapticFeedbackHelper.vibratePrayerAlert(context, isReminder = false)
      stopAndSaveSession(context, keepCompletedScreen = true)
      syncSensorState(context)
      return
    }

    if (stepFinished) {
      HapticFeedbackHelper.vibrateTargetReached(context)
    } else {
      HapticFeedbackHelper.vibrateTap(context)
    }
  }

  private fun stopAndSaveSession(context: Context, keepCompletedScreen: Boolean) {
    val current = _state.value
    sensorController?.stop()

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
      ioScope.launch {
        WatchSyncClient.sendZikrSession(context.applicationContext, record)
      }
    }

    if (keepCompletedScreen) {
      _state.value = current.copy(sessionActive = false)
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
    }
  }
}
