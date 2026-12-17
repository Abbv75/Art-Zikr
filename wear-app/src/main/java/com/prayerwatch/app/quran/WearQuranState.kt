package com.prayerwatch.app.quran

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class WearQuranState(
  val isActive: Boolean = false,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val isPausedForRepeat: Boolean = false,
  val surahNumber: Int = 1,
  val surahName: String = "",
  val reciterId: String = WearQuranCatalog.DEFAULT_RECITER_ID,
  val currentAyah: Int = 1,
  val totalAyahs: Int = 7,
  val fromAyah: Int = 1,
  val toAyah: Int = 7,
  val repeatPerAyah: Int = 1,
  val currentAyahRepeat: Int = 1,
  val loopCount: Int = 1,
  val source: String = "stream", // "offline" | "stream" | "phone"
  val error: String? = null
) {
  companion object {
    fun fromPhoneJson(json: String): WearQuranState? {
      return try {
        val obj = JSONObject(json)
        WearQuranState(
          isActive = obj.optBoolean("isActive", false),
          isPlaying = obj.optBoolean("isPlaying", false),
          isBuffering = obj.optBoolean("isBuffering", false),
          isPausedForRepeat = obj.optBoolean("isPausedForRepeat", false),
          surahNumber = obj.optInt("surahNumber", 1),
          surahName = obj.optString("surahName", ""),
          reciterId = obj.optString("reciterId", WearQuranCatalog.DEFAULT_RECITER_ID),
          currentAyah = obj.optInt("currentAyah", 1),
          totalAyahs = obj.optInt("totalAyahs", 7),
          fromAyah = obj.optInt("fromAyah", 1),
          toAyah = obj.optInt("toAyah", 7),
          repeatPerAyah = obj.optInt("repeatPerAyah", 1),
          currentAyahRepeat = obj.optInt("currentAyahRepeat", 1),
          loopCount = obj.optInt("loopCount", 1),
          source = "phone",
          error = if (obj.isNull("error")) null else obj.optString("error")
        )
      } catch (_: Exception) {
        null
      }
    }
  }
}

object RemoteQuranStateStore {
  private val _state = MutableStateFlow(WearQuranState(isActive = false, source = "phone"))
  val state: StateFlow<WearQuranState> = _state.asStateFlow()

  fun updateFromJson(json: String) {
    val parsed = WearQuranState.fromPhoneJson(json) ?: return
    _state.value = parsed
  }
}
