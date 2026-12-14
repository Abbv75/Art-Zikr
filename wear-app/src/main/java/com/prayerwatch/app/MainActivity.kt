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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.TimeTextDefaults
import com.prayerwatch.app.data.PrayerSchedulePayload
import com.prayerwatch.app.data.TapSensitivity
import com.prayerwatch.app.data.WatchStorage
import com.prayerwatch.app.data.ZikrItem
import com.prayerwatch.app.prayer.PrayerAlarmScheduler
import com.prayerwatch.app.prayer.SleepWakeService
import com.prayerwatch.app.sync.WatchWearListenerService
import com.prayerwatch.app.ui.AlarmScreen
import com.prayerwatch.app.ui.PrayerScreen
import com.prayerwatch.app.ui.ZikrScreen
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette
import com.prayerwatch.app.zikr.ZikrSessionService

class MainActivity : ComponentActivity() {
  private var currentRoute by mutableStateOf(ROUTE_PRAYERS)
  private var prayerPayload by mutableStateOf<PrayerSchedulePayload?>(null)
  private var zikrItems by mutableStateOf<List<ZikrItem>>(emptyList())
  private var isAmbient by mutableStateOf(false)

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
    requestRequiredPermissions()

    setContent {
      val zikrState by ZikrSessionService.state.collectAsState()
      val wakeAlarmState by SleepWakeService.alarmState.collectAsState()

      MaterialTheme {
        Scaffold(
          timeText = {
            if (!isAmbient && !wakeAlarmState.ringing) {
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

            currentRoute == ROUTE_ZIKR -> ZikrScreen(
              state = zikrState,
              isAmbient = isAmbient,
              onStartSession = {
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_START_SESSION)
              },
              onStopAndSave = {
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_STOP_AND_SAVE)
              },
              onFinishToHome = {
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_DISMISS_COMPLETED)
                currentRoute = ROUTE_PRAYERS
              },
              onReset = {
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_RESET)
              },
              onTouchTap = {
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_TOUCH_TAP)
              },
              onToggleSensor = {
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_TOGGLE_SENSOR)
              },
              onCycleSensitivity = {
                val next = when (zikrState.sensitivity) {
                  TapSensitivity.LOW -> TapSensitivity.MEDIUM
                  TapSensitivity.MEDIUM -> TapSensitivity.HIGH
                  TapSensitivity.HIGH -> TapSensitivity.LOW
                }
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_SET_SENSITIVITY) {
                  putExtra(ZikrSessionService.EXTRA_SENSITIVITY, next.name.lowercase())
                }
              },
              onSelectZikr = { item ->
                ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_SELECT_ZIKR) {
                  putExtra(ZikrSessionService.EXTRA_ZIKR_ID, item.id)
                }
              },
              onOpenPrayers = { currentRoute = ROUTE_PRAYERS }
            )

            else -> PrayerScreen(
              payload = prayerPayload,
              onOpenZikr = { currentRoute = ROUTE_ZIKR }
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
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  }

  override fun onPause() {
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
    ZikrSessionService.sendAction(this, ZikrSessionService.ACTION_RELOAD_CONFIG)
  }

  private fun handleIntentRoute(intent: Intent?) {
    val route = intent?.getStringExtra(EXTRA_ROUTE)
    if (route == ROUTE_ZIKR || route == ROUTE_PRAYERS || route == ROUTE_WAKE_ALARM) {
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
    const val ROUTE_WAKE_ALARM = "wake_alarm"
  }
}
