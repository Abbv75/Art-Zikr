package com.prayerwatch.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.TimeTextDefaults
import com.prayerwatch.app.data.PrayerSchedulePayload
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.data.ZikrItem
import com.prayerwatch.app.fasting.FastingAlarmScheduler
import com.prayerwatch.app.fasting.FastingAlertStateStore
import com.prayerwatch.app.fasting.FastingNotificationReceiver
import com.prayerwatch.app.prayer.PrayerAlarmScheduler
import com.prayerwatch.app.prayer.SleepWakeService
import com.prayerwatch.app.quran.WearQuranCache
import com.prayerwatch.app.sync.WatchWearListenerService
import com.prayerwatch.app.ui.AlarmScreen
import com.prayerwatch.app.ui.CoranScreen
import com.prayerwatch.app.ui.FastingAlertScreen
import com.prayerwatch.app.ui.PrayerScreen
import com.prayerwatch.app.ui.ZikrScreen
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette
import com.prayerwatch.app.zikr.WatchForegroundMode
import com.prayerwatch.app.zikr.ZikrSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private var currentRoute by mutableStateOf(ROUTE_PRAYERS)
  private var prayerPayload by mutableStateOf<PrayerSchedulePayload?>(null)
  private var zikrItems by mutableStateOf<List<ZikrItem>>(emptyList())
  private var isAmbient by mutableStateOf(false)
  private var isResumed by mutableStateOf(false)
  private var zikrSettingsPageVisible by mutableStateOf(false)

  private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
    override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
      isAmbient = true
    }

    override fun onExitAmbient() {
      isAmbient = false
    }
  }

  private val syncReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      reloadLocalData()
    }
  }

  private val permissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setShowWhenLocked(true)
    setTurnScreenOn(true)
    lifecycle.addObserver(AmbientLifecycleObserver(this, ambientCallback))

    handleIntentRoute(intent)
    reloadLocalData()
    PrayerAlarmScheduler.scheduleUpcoming(this)
    FastingAlarmScheduler.scheduleAll(this)
    requestRequiredPermissions()

    ZikrSessionManager.bindNavigationCallbacks(
      openZikr = { runOnUiThread { currentRoute = ROUTE_ZIKR } },
      openPrayers = { runOnUiThread { currentRoute = ROUTE_PRAYERS } }
    )

    setContent {
      val zikrState by ZikrSessionManager.state.collectAsState()
      val wakeAlarmState by SleepWakeService.alarmState.collectAsState()
      val fastingAlert by FastingAlertStateStore.activeAlert.collectAsState()
      val uiScope = rememberCoroutineScope()

      // Sensor & multi-tap gestures stay strictly foreground-only while screen is open.
      val foregroundMode = when {
        !isResumed || isAmbient || wakeAlarmState.ringing || fastingAlert != null || currentRoute == ROUTE_CORAN -> WatchForegroundMode.HIDDEN
        currentRoute == ROUTE_ZIKR && zikrSettingsPageVisible -> WatchForegroundMode.ZIKR_SETTINGS
        currentRoute == ROUTE_ZIKR -> WatchForegroundMode.ZIKR_COUNTER
        else -> WatchForegroundMode.PRAYERS
      }

      LaunchedEffect(foregroundMode) {
        ZikrSessionManager.setForegroundMode(this@MainActivity, foregroundMode)
      }

      MaterialTheme {
        Scaffold(
          timeText = {
            if (!isAmbient && !wakeAlarmState.ringing && fastingAlert == null) {
              TimeText(
                timeTextStyle = TimeTextDefaults.timeTextStyle(
                  color = WatchPalette.TextSecondary
                ).copy(fontFamily = BodyFontFamily)
              )
            }
          }
        ) {
          when {
            wakeAlarmState.ringing -> AlarmScreen(
              alarm = wakeAlarmState,
              onDismiss = {
                SleepWakeService.dismissAlarm(this)
                currentRoute = ROUTE_PRAYERS
              }
            )

            fastingAlert != null -> FastingAlertScreen(
              alert = fastingAlert!!,
              onConfirmFast = { targetDate ->
                uiScope.launch(Dispatchers.IO) {
                  FastingNotificationReceiver.handleConfirmFast(this@MainActivity, targetDate)
                }
                currentRoute = ROUTE_PRAYERS
              },
              onSkipFast = { targetDate ->
                uiScope.launch(Dispatchers.IO) {
                  FastingNotificationReceiver.handleSkipFast(this@MainActivity, targetDate)
                }
                currentRoute = ROUTE_PRAYERS
              },
              onSnoozeFast = { targetDate ->
                FastingNotificationReceiver.handleSnoozeFast(this@MainActivity, targetDate)
                currentRoute = ROUTE_PRAYERS
              },
              onDismissMilestone = {
                FastingNotificationReceiver.dismissMilestone(this@MainActivity)
                currentRoute = ROUTE_PRAYERS
              }
            )

            currentRoute == ROUTE_ZIKR -> ZikrScreen(
              state = zikrState,
              isAmbient = isAmbient,
              onStartSession = {
                ZikrSessionManager.startSession(this)
              },
              onStopAndSave = {
                ZikrSessionManager.stopAndSave(this)
              },
              onFinishToHome = {
                ZikrSessionManager.dismissCompleted(this)
                currentRoute = ROUTE_PRAYERS
              },
              onReset = {
                ZikrSessionManager.reset(this)
              },
              onTouchTap = {
                ZikrSessionManager.recordTouchTap(this)
              },
              onToggleSensor = {
                ZikrSessionManager.toggleSensor(this)
              },
              onSensitivityChanged = { level ->
                ZikrSessionManager.setSensitivity(this, level)
              },
              onTestModeChanged = { enabled ->
                zikrSettingsPageVisible = enabled
              },
              onResetTestCounter = {
                ZikrSessionManager.resetTestCounter()
              },
              onSelectZikr = { item ->
                ZikrSessionManager.selectZikr(this, item.id)
              },
              onOpenPrayers = { currentRoute = ROUTE_PRAYERS }
            )

            currentRoute == ROUTE_CORAN -> CoranScreen(
              onBackToPrayers = { currentRoute = ROUTE_PRAYERS }
            )

            else -> PrayerScreen(
              payload = prayerPayload,
              onOpenZikr = { currentRoute = ROUTE_ZIKR },
              onOpenCoran = { currentRoute = ROUTE_CORAN }
            )
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIntentRoute(intent)
  }

  override fun onResume() {
    super.onResume()
    isResumed = true
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  }

  override fun onPause() {
    isResumed = false
    ZikrSessionManager.setForegroundMode(this, WatchForegroundMode.HIDDEN)
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    super.onPause()
  }

  override fun onStart() {
    super.onStart()
    reloadLocalData()
    ContextCompat.registerReceiver(
      this,
      syncReceiver,
      IntentFilter(WatchWearListenerService.ACTION_DATA_SYNCED),
      ContextCompat.RECEIVER_NOT_EXPORTED
    )
  }

  override fun onStop() {
    try {
      unregisterReceiver(syncReceiver)
    } catch (_: IllegalArgumentException) {
    }
    super.onStop()
  }

  private fun reloadLocalData() {
    prayerPayload = WatchStorage.loadPrayerPayload(this)
    zikrItems = WatchStorage.loadZikrConfig(this).items
    ZikrSessionManager.reloadConfig(this)
    WearQuranCache.refresh(this)
  }

  private fun handleIntentRoute(intent: Intent?) {
    val route = intent?.getStringExtra(EXTRA_ROUTE)
    if (route == ROUTE_ZIKR || route == ROUTE_PRAYERS || route == ROUTE_CORAN || route == ROUTE_WAKE_ALARM || route == ROUTE_FASTING_ALERT) {
      currentRoute = route
    }
  }

  private fun requestRequiredPermissions() {
    val needed = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      needed += Manifest.permission.POST_NOTIFICATIONS
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
    ) {
      needed += Manifest.permission.ACTIVITY_RECOGNITION
    }
    if (needed.isNotEmpty()) {
      permissionLauncher.launch(needed.toTypedArray())
    }
  }

  companion object {
    const val EXTRA_ROUTE = "extra_route"
    const val ROUTE_PRAYERS = "prayers"
    const val ROUTE_ZIKR = "zikr"
    const val ROUTE_CORAN = "coran"
    const val ROUTE_WAKE_ALARM = "wake_alarm"
    const val ROUTE_FASTING_ALERT = "fasting_alert"
  }
}
