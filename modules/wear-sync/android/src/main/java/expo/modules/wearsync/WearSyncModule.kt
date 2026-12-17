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
import expo.modules.wearsync.quran.CachedSurahEntry
import expo.modules.wearsync.quran.QuranCacheManager
import expo.modules.wearsync.quran.QuranPlaybackService
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

class WearSyncModule : Module() {
  private var isModuleActive: Boolean = false
  private var syncReceiver: BroadcastReceiver? = null

  private fun safeSendEvent(name: String, body: Map<String, Any?>) {
    if (!isModuleActive) return
    try {
      sendEvent(name, body)
    } catch (_: Exception) {
    }
  }

  override fun definition() = ModuleDefinition {
    Name("WearSync")

    Events(
      "onZikrSessionReceived",
      "onQuranPlaybackState",
      "onQuranTransferProgress",
      "onWatchQuranCatalogUpdated",
      "onFastingResponseReceived"
    )

    OnCreate {
      isModuleActive = true
      val context = appContext.reactContext ?: return@OnCreate
      val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          when (intent?.action) {
            PhoneWearListenerService.ACTION_ZIKR_SESSION_RECEIVED -> {
              val payload = intent.getStringExtra(PhoneWearListenerService.EXTRA_PAYLOAD) ?: return
              safeSendEvent("onZikrSessionReceived", mapOf("payload" to payload))
            }
            QuranPlaybackService.ACTION_QURAN_STATE_CHANGED -> {
              val payload = intent.getStringExtra(QuranPlaybackService.EXTRA_STATE_JSON) ?: return
              safeSendEvent("onQuranPlaybackState", mapOf("payload" to payload))
            }
            PhoneWearListenerService.ACTION_WATCH_QURAN_CATALOG_UPDATED -> {
              val payload = intent.getStringExtra(PhoneWearListenerService.EXTRA_PAYLOAD) ?: return
              safeSendEvent("onWatchQuranCatalogUpdated", mapOf("payload" to payload))
            }
            PhoneWearListenerService.ACTION_FASTING_RESPONSE_RECEIVED -> {
              val payload = intent.getStringExtra(PhoneWearListenerService.EXTRA_PAYLOAD) ?: return
              safeSendEvent("onFastingResponseReceived", mapOf("payload" to payload))
            }
          }
        }
      }
      val filter = IntentFilter().apply {
        addAction(PhoneWearListenerService.ACTION_ZIKR_SESSION_RECEIVED)
        addAction(QuranPlaybackService.ACTION_QURAN_STATE_CHANGED)
        addAction(PhoneWearListenerService.ACTION_WATCH_QURAN_CATALOG_UPDATED)
        addAction(PhoneWearListenerService.ACTION_FASTING_RESPONSE_RECEIVED)
      }
      ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
      syncReceiver = receiver
    }

    OnDestroy {
      isModuleActive = false
      val context = appContext.reactContext
      val receiver = syncReceiver
      if (context != null && receiver != null) {
        try {
          context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
        }
      }
      syncReceiver = null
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

    // --- Quran Playback Controls ---

    AsyncFunction("quranPlay") { configJson: String ->
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchPlay(context, configJson)
      true
    }

    AsyncFunction("quranTogglePlayPause") {
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchSimpleAction(context, QuranPlaybackService.ACTION_TOGGLE)
      true
    }

    AsyncFunction("quranStop") {
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchSimpleAction(context, QuranPlaybackService.ACTION_STOP)
      true
    }

    AsyncFunction("quranNextAyah") {
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchSimpleAction(context, QuranPlaybackService.ACTION_NEXT)
      true
    }

    AsyncFunction("quranPreviousAyah") {
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchSimpleAction(context, QuranPlaybackService.ACTION_PREV)
      true
    }

    AsyncFunction("quranJumpAyah") { ayah: Int ->
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchJumpAyah(context, ayah)
      true
    }

    AsyncFunction("quranUpdateHifz") { fromAyah: Int, toAyah: Int, repeatPerAyah: Int, pauseMode: String ->
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranPlaybackService.dispatchUpdateHifz(context, fromAyah, toAyah, repeatPerAyah, pauseMode)
      true
    }

    AsyncFunction("quranGetState") {
      QuranPlaybackService.latestState.toJsonString()
    }

    // --- Quran Offline Cache & Watch Transfer ---

    AsyncFunction("quranListDownloaded") {
      val context = appContext.reactContext ?: return@AsyncFunction "[]"
      CachedSurahEntry.listToJson(QuranCacheManager.listDownloadedSurahs(context))
    }

    AsyncFunction("quranDownloadSurah") Coroutine { reciterId: String, surahNumber: Int, totalAyahs: Int ->
      val context = appContext.reactContext ?: return@Coroutine false
      QuranCacheManager.downloadSurah(context, reciterId, surahNumber, totalAyahs.coerceAtLeast(1)) { done, total ->
        safeSendEvent(
          "onQuranTransferProgress",
          mapOf(
            "reciterId" to reciterId,
            "surahNumber" to surahNumber,
            "kind" to "download",
            "stage" to if (done >= total) "done" else "downloading",
            "progress" to (done.toDouble() / total.coerceAtLeast(1))
          )
        )
      }
    }

    AsyncFunction("quranDeleteSurah") { reciterId: String, surahNumber: Int ->
      val context = appContext.reactContext ?: return@AsyncFunction false
      QuranCacheManager.deleteSurah(context, reciterId, surahNumber)
    }

    AsyncFunction("quranSendSurahToWatch") Coroutine { reciterId: String, surahNumber: Int, totalAyahs: Int ->
      val context = appContext.reactContext ?: return@Coroutine false
      QuranCacheManager.sendSurahToWatch(context, reciterId, surahNumber, totalAyahs.coerceAtLeast(1)) { stage, progress ->
        safeSendEvent(
          "onQuranTransferProgress",
          mapOf(
            "reciterId" to reciterId,
            "surahNumber" to surahNumber,
            "kind" to "watch",
            "stage" to stage,
            "progress" to progress
          )
        )
      }
    }

    AsyncFunction("quranGetWatchCatalog") {
      val context = appContext.reactContext ?: return@AsyncFunction "[]"
      PhoneWearListenerService.loadWatchQuranCatalog(context)
    }

    AsyncFunction("quranDeleteFromWatch") Coroutine { reciterId: String, surahNumber: Int ->
      val context = appContext.reactContext ?: return@Coroutine false
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      if (nodes.isEmpty()) return@Coroutine false
      val payload = JSONObject().apply {
        put("reciterId", reciterId)
        put("surahNumber", surahNumber)
      }.toString().toByteArray(Charsets.UTF_8)
      val msgClient = Wearable.getMessageClient(context)
      for (node in nodes) {
        msgClient.sendMessage(node.id, QuranPlaybackService.PATH_QURAN_DELETE_CACHE, payload).await()
      }
      true
    }

    // --- Fasting Sync & Watch Test Prompt ---

    AsyncFunction("flushPendingFastingResponses") {
      val context = appContext.reactContext ?: return@AsyncFunction emptyList<String>()
      PhoneWearListenerService.drainPendingFastingResponses(context)
    }

    AsyncFunction("sendTestFastingPrompt") Coroutine { targetDateIso: String ->
      val context = appContext.reactContext ?: return@Coroutine false
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      if (nodes.isEmpty()) return@Coroutine false
      val payload = JSONObject().apply {
        put("date", targetDateIso)
      }.toString().toByteArray(Charsets.UTF_8)
      val msgClient = Wearable.getMessageClient(context)
      for (node in nodes) {
        msgClient.sendMessage(node.id, PhoneWearListenerService.PATH_FASTING_TEST_PROMPT, payload).await()
      }
      true
    }
  }
}
