package expo.modules.wearsync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import expo.modules.kotlin.functions.Coroutine
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import kotlinx.coroutines.tasks.await

class WearSyncModule : Module() {
  private var sessionReceiver: BroadcastReceiver? = null

  override fun definition() = ModuleDefinition {
    Name("WearSync")

    Events("onZikrSessionReceived")

    OnCreate {
      val context = appContext.reactContext ?: return@OnCreate
      val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          val payload = intent?.getStringExtra(PhoneWearListenerService.EXTRA_PAYLOAD) ?: return
          sendEvent("onZikrSessionReceived", mapOf("payload" to payload))
        }
      }
      val filter = IntentFilter(PhoneWearListenerService.ACTION_ZIKR_SESSION_RECEIVED)
      ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
      sessionReceiver = receiver
    }

    OnDestroy {
      val context = appContext.reactContext
      val receiver = sessionReceiver
      if (context != null && receiver != null) {
        try {
          context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
          // Receiver was not registered
        }
      }
      sessionReceiver = null
    }

    AsyncFunction("getConnectedWatchName") Coroutine { ->
      val context = appContext.reactContext ?: return@Coroutine null
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      nodes.firstOrNull()?.displayName
    }

    AsyncFunction("putDataItem") Coroutine { path: String, jsonPayload: String ->
      val context = appContext.reactContext ?: return@Coroutine false
      val request = PutDataMapRequest.create(path).apply {
        dataMap.putString("payload", jsonPayload)
        dataMap.putLong("updatedAt", System.currentTimeMillis())
      }.asPutDataRequest().setUrgent()

      Wearable.getDataClient(context).putDataItem(request).await()
      true
    }

    AsyncFunction("flushPendingSessions") {
      val context = appContext.reactContext ?: return@AsyncFunction emptyList<String>()
      PhoneWearListenerService.drainPendingSessions(context)
    }
  }
}
