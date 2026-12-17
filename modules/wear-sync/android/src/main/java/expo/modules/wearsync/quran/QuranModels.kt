package expo.modules.wearsync.quran

import org.json.JSONArray
import org.json.JSONObject

data class ReciterSpec(
  val id: String,
  val displayName: String,
  val everyAyahFolder: String
)

enum class PauseMode(val wireValue: String) {
  NONE("none"),
  FIXED_3S("3s"),
  FIXED_5S("5s"),
  MATCH_AYAH("match");

  companion object {
    fun fromWire(value: String?): PauseMode {
      return entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NONE
    }
  }
}

data class QuranPlaybackConfig(
  val surahNumber: Int,
  val surahName: String,
  val totalAyahs: Int,
  val reciterId: String = QuranReciters.DEFAULT_ID,
  val fromAyah: Int = 1,
  val toAyah: Int = totalAyahs,
  val startAyah: Int = fromAyah,
  val repeatPerAyah: Int = 1, // 0 = infinite single-verse repeat
  val pauseMode: PauseMode = PauseMode.NONE
) {
  fun normalized(): QuranPlaybackConfig {
    val safeSurah = surahNumber.coerceIn(1, 114)
    val safeTotal = totalAyahs.coerceAtLeast(1)
    val safeFrom = fromAyah.coerceIn(1, safeTotal)
    val safeTo = toAyah.coerceIn(safeFrom, safeTotal)
    val safeStart = startAyah.coerceIn(safeFrom, safeTo)
    val safeRepeat = if (repeatPerAyah <= 0) 0 else repeatPerAyah.coerceAtMost(99)
    val safeReciter = QuranReciters.resolve(reciterId).id
    return copy(
      surahNumber = safeSurah,
      totalAyahs = safeTotal,
      reciterId = safeReciter,
      fromAyah = safeFrom,
      toAyah = safeTo,
      startAyah = safeStart,
      repeatPerAyah = safeRepeat
    )
  }

  companion object {
    fun fromJson(json: String): QuranPlaybackConfig? {
      return try {
        val obj = JSONObject(json)
        val surah = obj.optInt("surahNumber", 0)
        if (surah !in 1..114) return null
        val total = obj.optInt("totalAyahs", 1).coerceAtLeast(1)
        val from = obj.optInt("fromAyah", 1)
        val to = obj.optInt("toAyah", total)
        val start = obj.optInt("startAyah", from)
        QuranPlaybackConfig(
          surahNumber = surah,
          surahName = obj.optString("surahName", "Sourate $surah"),
          totalAyahs = total,
          reciterId = obj.optString("reciterId", QuranReciters.DEFAULT_ID),
          fromAyah = from,
          toAyah = to,
          startAyah = start,
          repeatPerAyah = obj.optInt("repeatPerAyah", 1),
          pauseMode = PauseMode.fromWire(obj.optString("pauseMode", "none"))
        ).normalized()
      } catch (_: Exception) {
        null
      }
    }
  }
}

data class QuranPlaybackState(
  val isActive: Boolean = false,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val isPausedForRepeat: Boolean = false,
  val surahNumber: Int = 1,
  val surahName: String = "",
  val reciterId: String = QuranReciters.DEFAULT_ID,
  val currentAyah: Int = 1,
  val totalAyahs: Int = 7,
  val fromAyah: Int = 1,
  val toAyah: Int = 7,
  val repeatPerAyah: Int = 1,
  val currentAyahRepeat: Int = 1,
  val loopCount: Int = 1,
  val pauseMode: PauseMode = PauseMode.NONE,
  val source: String = "stream", // "offline" | "stream"
  val error: String? = null,
  val updatedAt: Long = System.currentTimeMillis()
) {
  fun toJsonString(): String {
    return JSONObject().apply {
      put("isActive", isActive)
      put("isPlaying", isPlaying)
      put("isBuffering", isBuffering)
      put("isPausedForRepeat", isPausedForRepeat)
      put("surahNumber", surahNumber)
      put("surahName", surahName)
      put("reciterId", reciterId)
      put("currentAyah", currentAyah)
      put("totalAyahs", totalAyahs)
      put("fromAyah", fromAyah)
      put("toAyah", toAyah)
      put("repeatPerAyah", repeatPerAyah)
      put("currentAyahRepeat", currentAyahRepeat)
      put("loopCount", loopCount)
      put("pauseMode", pauseMode.wireValue)
      put("source", source)
      if (error != null) put("error", error) else put("error", JSONObject.NULL)
      put("updatedAt", updatedAt)
    }.toString()
  }
}

data class CachedSurahEntry(
  val reciterId: String,
  val surahNumber: Int,
  val ayahCount: Int,
  val sizeBytes: Long
) {
  fun toJsonObject(): JSONObject {
    return JSONObject().apply {
      put("reciterId", reciterId)
      put("surahNumber", surahNumber)
      put("ayahCount", ayahCount)
      put("sizeBytes", sizeBytes)
    }
  }

  companion object {
    fun listToJson(entries: List<CachedSurahEntry>): String {
      val arr = JSONArray()
      for (entry in entries) arr.put(entry.toJsonObject())
      return arr.toString()
    }
  }
}

object QuranReciters {
  const val DEFAULT_ID = "husary"

  val ALL: List<ReciterSpec> = listOf(
    ReciterSpec("husary", "Al-Husary", "Husary_128kbps"),
    ReciterSpec("alafasy", "Al-Afasy", "Alafasy_128kbps"),
    ReciterSpec("minshawi", "Al-Minshawi", "Minshawy_Murattal_128kbps"),
    ReciterSpec("sudais", "As-Sudais", "Abdurrahmaan_As-Sudais_64kbps")
  )

  fun resolve(reciterId: String?): ReciterSpec {
    return ALL.firstOrNull { it.id.equals(reciterId, ignoreCase = true) } ?: ALL.first()
  }

  fun buildAyahAudioUrl(reciterId: String, surahNumber: Int, ayahNumber: Int): String {
    val folder = resolve(reciterId).everyAyahFolder
    val sss = surahNumber.coerceIn(1, 114).toString().padStart(3, '0')
    val aaa = ayahNumber.coerceIn(1, 286).toString().padStart(3, '0')
    return "https://everyayah.com/data/$folder/${sss}${aaa}.mp3"
  }
}
