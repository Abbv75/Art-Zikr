package com.prayerwatch.app.quran

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class WearCachedSurah(
  val reciterId: String,
  val surahNumber: Int,
  val ayahCount: Int,
  val sizeBytes: Long
)

object WearQuranCache {
  private const val CACHE_ROOT = "quran_cache"
  private val _cachedSurahs = MutableStateFlow<List<WearCachedSurah>>(emptyList())
  val cachedSurahs: StateFlow<List<WearCachedSurah>> = _cachedSurahs.asStateFlow()

  private fun cacheRoot(context: Context): File {
    return File(context.filesDir, CACHE_ROOT).apply { if (!exists()) mkdirs() }
  }

  private fun surahDir(context: Context, reciterId: String, surahNumber: Int): File {
    val safeReciter = WearQuranCatalog.resolveReciter(reciterId).id
    val surahFolder = surahNumber.coerceIn(1, 114).toString().padStart(3, '0')
    return File(File(cacheRoot(context), safeReciter), surahFolder)
  }

  fun getLocalAyahFile(
    context: Context,
    reciterId: String,
    surahNumber: Int,
    ayahNumber: Int
  ): File? {
    val fileName = "${ayahNumber.coerceIn(1, 286).toString().padStart(3, '0')}.mp3"
    val file = File(surahDir(context, reciterId, surahNumber), fileName)
    return if (file.exists() && file.length() > 256L) file else null
  }

  fun isSurahCached(context: Context, reciterId: String, surahNumber: Int): Boolean {
    val expected = WearQuranCatalog.findSurah(surahNumber).ayahCount
    val dir = surahDir(context, reciterId, surahNumber)
    if (!dir.exists()) return false
    val count = dir.listFiles()?.count { it.isFile && it.name.endsWith(".mp3") && it.length() > 256L } ?: 0
    return count >= expected
  }

  fun refresh(context: Context): List<WearCachedSurah> {
    val root = cacheRoot(context)
    val items = mutableListOf<WearCachedSurah>()
    val reciterDirs = root.listFiles()?.filter { it.isDirectory } ?: emptyList()
    for (reciterDir in reciterDirs) {
      val sDirs = reciterDir.listFiles()?.filter { it.isDirectory } ?: continue
      for (sDir in sDirs) {
        val surahNum = sDir.name.toIntOrNull() ?: continue
        val mp3s = sDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp3") && it.length() > 256L }
          ?: continue
        if (mp3s.isEmpty()) continue
        items += WearCachedSurah(
          reciterId = reciterDir.name,
          surahNumber = surahNum,
          ayahCount = mp3s.size,
          sizeBytes = mp3s.sumOf { it.length() }
        )
      }
    }
    val sorted = items.sortedWith(compareBy<WearCachedSurah> { it.surahNumber }.thenBy { it.reciterId })
    _cachedSurahs.value = sorted
    return sorted
  }

  fun toCatalogJson(entries: List<WearCachedSurah>): String {
    val arr = JSONArray()
    for (e in entries) {
      arr.put(
        JSONObject().apply {
          put("reciterId", e.reciterId)
          put("surahNumber", e.surahNumber)
          put("ayahCount", e.ayahCount)
          put("sizeBytes", e.sizeBytes)
        }
      )
    }
    return arr.toString()
  }

  fun deleteSurah(context: Context, reciterId: String, surahNumber: Int): List<WearCachedSurah> {
    val dir = surahDir(context, reciterId, surahNumber)
    if (dir.exists()) dir.deleteRecursively()
    return refresh(context)
  }

  /**
   * Unpacks a STORED ZIP stream sent from the phone into local offline watch storage.
   */
  fun importZipStream(
    context: Context,
    reciterId: String,
    surahNumber: Int,
    inputStream: InputStream
  ): Boolean {
    val targetDir = surahDir(context, reciterId, surahNumber)
    val stagingDir = File(targetDir.parentFile, "${targetDir.name}_staging").apply {
      if (exists()) deleteRecursively()
      mkdirs()
    }
    var extractedCount = 0
    return try {
      ZipInputStream(BufferedInputStream(inputStream, 32 * 1024)).use { zis ->
        val buf = ByteArray(16 * 1024)
        while (true) {
          val entry = zis.nextEntry ?: break
          val safeName = File(entry.name).name
          if (!entry.isDirectory && safeName.endsWith(".mp3")) {
            val outFile = File(stagingDir, safeName)
            FileOutputStream(outFile).use { fos ->
              while (true) {
                val read = zis.read(buf)
                if (read <= 0) break
                fos.write(buf, 0, read)
              }
            }
            if (outFile.length() > 256L) extractedCount += 1
          }
          zis.closeEntry()
        }
      }
      if (extractedCount == 0) {
        stagingDir.deleteRecursively()
        return false
      }
      if (targetDir.exists()) targetDir.deleteRecursively()
      targetDir.parentFile?.mkdirs()
      val renamed = stagingDir.renameTo(targetDir)
      if (!renamed) {
        stagingDir.copyRecursively(targetDir, overwrite = true)
        stagingDir.deleteRecursively()
      }
      refresh(context)
      true
    } catch (_: Exception) {
      stagingDir.deleteRecursively()
      false
    }
  }
}
