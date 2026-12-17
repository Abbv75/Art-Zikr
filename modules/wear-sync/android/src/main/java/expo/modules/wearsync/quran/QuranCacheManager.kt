package expo.modules.wearsync.quran

import android.content.Context
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object QuranCacheManager {
  const val PATH_BUNDLE_PREFIX = "/quran/bundle"
  private const val CACHE_ROOT = "quran_cache"
  private const val MAX_CONCURRENT_DOWNLOADS = 3

  private fun cacheRoot(context: Context): File {
    return File(context.filesDir, CACHE_ROOT).apply { if (!exists()) mkdirs() }
  }

  private fun surahDir(context: Context, reciterId: String, surahNumber: Int): File {
    val safeReciter = QuranReciters.resolve(reciterId).id
    val surahFolder = surahNumber.coerceIn(1, 114).toString().padStart(3, '0')
    return File(File(cacheRoot(context), safeReciter), surahFolder)
  }

  fun getLocalAyahFile(
    context: Context,
    reciterId: String,
    surahNumber: Int,
    ayahNumber: Int
  ): File? {
    val name = "${ayahNumber.coerceIn(1, 286).toString().padStart(3, '0')}.mp3"
    val file = File(surahDir(context, reciterId, surahNumber), name)
    return if (file.exists() && file.length() > 256L) file else null
  }

  fun isSurahComplete(
    context: Context,
    reciterId: String,
    surahNumber: Int,
    totalAyahs: Int
  ): Boolean {
    val dir = surahDir(context, reciterId, surahNumber)
    if (!dir.exists()) return false
    for (ayah in 1..totalAyahs) {
      val name = "${ayah.toString().padStart(3, '0')}.mp3"
      val f = File(dir, name)
      if (!f.exists() || f.length() <= 256L) return false
    }
    return true
  }

  fun listDownloadedSurahs(context: Context): List<CachedSurahEntry> {
    val root = cacheRoot(context)
    val result = mutableListOf<CachedSurahEntry>()
    val reciterDirs = root.listFiles()?.filter { it.isDirectory } ?: return result
    for (reciterDir in reciterDirs) {
      val surahDirs = reciterDir.listFiles()?.filter { it.isDirectory } ?: continue
      for (sDir in surahDirs) {
        val surahNum = sDir.name.toIntOrNull() ?: continue
        val mp3s = sDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp3") && it.length() > 256L }
          ?: continue
        if (mp3s.isEmpty()) continue
        val totalBytes = mp3s.sumOf { it.length() }
        result += CachedSurahEntry(
          reciterId = reciterDir.name,
          surahNumber = surahNum,
          ayahCount = mp3s.size,
          sizeBytes = totalBytes
        )
      }
    }
    return result.sortedWith(compareBy<CachedSurahEntry> { it.surahNumber }.thenBy { it.reciterId })
  }

  fun deleteSurah(context: Context, reciterId: String, surahNumber: Int): Boolean {
    val dir = surahDir(context, reciterId, surahNumber)
    return if (dir.exists()) dir.deleteRecursively() else true
  }

  suspend fun downloadSurah(
    context: Context,
    reciterId: String,
    surahNumber: Int,
    totalAyahs: Int,
    onProgress: (completed: Int, total: Int) -> Unit
  ): Boolean = withContext(Dispatchers.IO) {
    val safeReciter = QuranReciters.resolve(reciterId).id
    val dir = surahDir(context, safeReciter, surahNumber)
    if (!dir.exists()) dir.mkdirs()

    val completed = AtomicInteger(0)
    val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)

    val allSucceeded = coroutineScope {
      (1..totalAyahs).map { ayah ->
        async(Dispatchers.IO) {
          semaphore.withPermit {
            val fileName = "${ayah.toString().padStart(3, '0')}.mp3"
            val target = File(dir, fileName)
            if (target.exists() && target.length() > 256L) {
              val done = completed.incrementAndGet()
              onProgress(done, totalAyahs)
              return@withPermit true
            }
            val url = QuranReciters.buildAyahAudioUrl(safeReciter, surahNumber, ayah)
            val ok = downloadFileAtomic(url, target)
            if (ok) {
              val done = completed.incrementAndGet()
              onProgress(done, totalAyahs)
            }
            ok
          }
        }
      }.awaitAll().all { it }
    }

    allSucceeded
  }

  private fun downloadFileAtomic(urlString: String, target: File): Boolean {
    val tmp = File(target.parentFile, "${target.name}.tmp")
    var connection: HttpURLConnection? = null
    return try {
      connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 20_000
        requestMethod = "GET"
      }
      if (connection.responseCode !in 200..299) {
        return false
      }
      connection.inputStream.use { input ->
        FileOutputStream(tmp).use { output ->
          input.copyTo(output, bufferSize = 16 * 1024)
        }
      }
      if (tmp.length() <= 256L) {
        tmp.delete()
        return false
      }
      if (target.exists()) target.delete()
      tmp.renameTo(target)
    } catch (_: Exception) {
      tmp.delete()
      false
    } finally {
      connection?.disconnect()
    }
  }

  /**
   * Ensures surah is cached locally, packs MP3s into an uncompressed (STORED) ZIP,
   * and streams it to the connected Galaxy Watch via Wearable ChannelClient.
   */
  suspend fun sendSurahToWatch(
    context: Context,
    reciterId: String,
    surahNumber: Int,
    totalAyahs: Int,
    onProgress: (stage: String, progress: Double) -> Unit
  ): Boolean = withContext(Dispatchers.IO) {
    val safeReciter = QuranReciters.resolve(reciterId).id

    // Step 1: Ensure local files exist (0% -> 50%)
    if (!isSurahComplete(context, safeReciter, surahNumber, totalAyahs)) {
      val downloaded = downloadSurah(context, safeReciter, surahNumber, totalAyahs) { done, total ->
        onProgress("downloading", (done.toDouble() / total.coerceAtLeast(1)) * 0.5)
      }
      if (!downloaded) return@withContext false
    } else {
      onProgress("downloading", 0.5)
    }

    // Step 2: Locate connected watch node (prefer nearby active node)
    val nodes = Wearable.getNodeClient(context).connectedNodes.await()
    val watchNode = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: return@withContext false

    // Step 3: Build STORED ZIP (zero CPU compression overhead for MP3)
    val dir = surahDir(context, safeReciter, surahNumber)
    val zipFile = File(context.cacheDir, "quran_bundle_${safeReciter}_${surahNumber}.zip")
    try {
      packStoredZip(dir, totalAyahs, zipFile)
      onProgress("sending", 0.55)

      val channelClient = Wearable.getChannelClient(context)
      val channelPath = "$PATH_BUNDLE_PREFIX/$safeReciter/$surahNumber/$totalAyahs"
      val channel = channelClient.openChannel(watchNode.id, channelPath).await()
      try {
        val outputStream = channelClient.getOutputStream(channel).await()
        val totalBytes = zipFile.length().coerceAtLeast(1L)
        var sentBytes = 0L
        var lastReportedPct = 55
        FileInputStream(zipFile).use { input ->
          BufferedOutputStream(outputStream, 32 * 1024).use { out ->
            val buf = ByteArray(16 * 1024)
            while (true) {
              val read = input.read(buf)
              if (read <= 0) break
              out.write(buf, 0, read)
              sentBytes += read
              val pct = 55 + ((sentBytes.toDouble() / totalBytes) * 45.0).toInt()
              if (pct >= lastReportedPct + 3 || pct >= 100) {
                lastReportedPct = pct.coerceAtMost(100)
                onProgress("sending", lastReportedPct / 100.0)
              }
            }
            out.flush()
          }
        }
        onProgress("done", 1.0)
        true
      } finally {
        try {
          channelClient.close(channel).await()
        } catch (_: Exception) {
        }
      }
    } catch (_: Exception) {
      false
    } finally {
      zipFile.delete()
    }
  }

  private fun packStoredZip(surahDir: File, totalAyahs: Int, outZip: File) {
    if (outZip.exists()) outZip.delete()
    ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip))).use { zos ->
      zos.setLevel(0)
      for (ayah in 1..totalAyahs) {
        val fileName = "${ayah.toString().padStart(3, '0')}.mp3"
        val file = File(surahDir, fileName)
        if (!file.exists()) continue
        val crc = CRC32()
        val bytes = file.readBytes()
        crc.update(bytes)
        val entry = ZipEntry(fileName).apply {
          method = ZipEntry.STORED
          size = bytes.size.toLong()
          compressedSize = bytes.size.toLong()
          this.crc = crc.value
        }
        zos.putNextEntry(entry)
        zos.write(bytes)
        zos.closeEntry()
      }
    }
  }
}
