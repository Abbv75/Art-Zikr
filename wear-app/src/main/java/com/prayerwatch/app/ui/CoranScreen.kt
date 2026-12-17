package com.prayerwatch.app.ui

import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Text
import com.prayerwatch.app.quran.RemoteQuranStateStore
import com.prayerwatch.app.quran.WearQuranCache
import com.prayerwatch.app.quran.WearQuranCatalog
import com.prayerwatch.app.quran.WearQuranPlaybackService
import com.prayerwatch.app.quran.WearSurahInfo
import com.prayerwatch.app.sync.WatchSyncClient
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

private enum class PlaybackTarget {
  WATCH,
  PHONE
}

private val REPEAT_CYCLE = listOf(1, 3, 5, 7, 0)

@Composable
fun CoranScreen(
  onBackToPrayers: () -> Unit
) {
  val context = LocalContext.current
  val localState by WearQuranPlaybackService.state.collectAsState()
  val remoteState by RemoteQuranStateStore.state.collectAsState()
  val cachedSurahs by WearQuranCache.cachedSurahs.collectAsState()

  var target by remember { mutableStateOf(PlaybackTarget.WATCH) }
  var selectedReciterIdx by remember { mutableIntStateOf(0) }
  var selectedRepeat by remember { mutableIntStateOf(1) }
  var sortByShortest by remember { mutableStateOf(false) }
  var volumeHint by remember { mutableStateOf<String?>(null) }
  var watchVolumePct by remember {
    mutableIntStateOf(
      try {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        ((cur * 100f) / max).toInt()
      } catch (_: Exception) {
        50
      }
    )
  }

  val reciter = WearQuranCatalog.RECITERS[selectedReciterIdx % WearQuranCatalog.RECITERS.size]
  val activeState = if (target == PlaybackTarget.WATCH) localState else remoteState

  val pagerState = rememberPagerState(pageCount = { 2 })
  val listState = rememberScalingLazyListState()
  val scope = rememberCoroutineScope()

  LaunchedEffect(Unit) {
    WearQuranCache.refresh(context)
    scope.launch(Dispatchers.IO) {
      WatchSyncClient.sendQuranCommand(context, JSONObject().put("action", "request_state"))
    }
  }

  BackHandler {
    if (pagerState.currentPage > 0) {
      scope.launch { pagerState.animateScrollToPage(0) }
    } else {
      onBackToPrayers()
    }
  }

  fun launchSurah(surah: WearSurahInfo) {
    if (target == PlaybackTarget.WATCH) {
      WearQuranPlaybackService.playSurah(context, surah.number, reciter.id, selectedRepeat)
    } else {
      // Mutual exclusion: stop watch audio before starting phone playback
      WearQuranPlaybackService.stop(context)
      val cmd = JSONObject().apply {
        put("action", "play")
        put("surahNumber", surah.number)
        put("surahName", surah.name)
        put("totalAyahs", surah.ayahCount)
        put("reciterId", reciter.id)
        put("fromAyah", 1)
        put("toAyah", surah.ayahCount)
        put("repeatPerAyah", selectedRepeat)
        put("pauseMode", "none")
      }
      scope.launch(Dispatchers.IO) {
        WatchSyncClient.sendQuranCommand(context, cmd)
      }
    }
    scope.launch { pagerState.animateScrollToPage(0) }
  }

  fun sendPhoneAction(action: String) {
    scope.launch(Dispatchers.IO) {
      WatchSyncClient.sendQuranCommand(context, JSONObject().put("action", action))
    }
  }

  fun cycleVolume() {
    if (target == PlaybackTarget.WATCH) {
      try {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val curPct = (cur * 100f) / max
        val nextPct = when {
          curPct < 24f -> 25
          curPct < 49f -> 50
          curPct < 74f -> 75
          curPct < 98f -> 100
          else -> 25
        }
        val targetVol = ((max * nextPct) / 100f).toInt().coerceIn(1, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
        watchVolumePct = nextPct
        volumeHint = "Vol $nextPct%"
      } catch (_: Exception) {
      }
    } else {
      sendPhoneAction("cycle_volume")
      volumeHint = "Vol Tél"
    }
  }

  LaunchedEffect(volumeHint) {
    if (volumeHint != null) {
      kotlinx.coroutines.delay(1800L)
      volumeHint = null
    }
  }

  fun cycleRepeat() {
    val curIdx = REPEAT_CYCLE.indexOf(if (activeState.isActive) activeState.repeatPerAyah else selectedRepeat)
    val nextVal = REPEAT_CYCLE[(curIdx + 1) % REPEAT_CYCLE.size]
    selectedRepeat = nextVal
    if (activeState.isActive) {
      if (target == PlaybackTarget.WATCH) {
        WearQuranPlaybackService.setRepeat(context, nextVal)
      } else {
        val cmd = JSONObject().apply {
          put("action", "update_hifz")
          put("fromAyah", activeState.fromAyah)
          put("toAyah", activeState.toAyah)
          put("repeatPerAyah", nextVal)
          put("pauseMode", "none")
        }
        scope.launch(Dispatchers.IO) {
          WatchSyncClient.sendQuranCommand(context, cmd)
        }
      }
    }
  }

  val cachedForReciter = remember(cachedSurahs, reciter.id) {
    cachedSurahs.filter { it.reciterId == reciter.id }.map { it.surahNumber }.toSet()
  }

  VerticalPager(
    state = pagerState,
    modifier = Modifier
      .fillMaxSize()
      .background(WatchPalette.Background)
      .wearRotaryVerticalPager(pagerState = pagerState, nestedListState = listState)
  ) { page ->
    if (page == 0) {
      // Page 0: Top toggle + repeat pill, center info, 3-button transport, bottom volume + Stop
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(top = 24.dp, bottom = 12.dp, start = 14.dp, end = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        // Top row: [Montre | Tél] + repeat multiplier pill (×1/3/5/7/∞)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Surface)
              .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(50))
              .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            TogglePill(
              label = "Montre",
              selected = target == PlaybackTarget.WATCH,
              onClick = { target = PlaybackTarget.WATCH }
            )
            TogglePill(
              label = "Tél",
              selected = target == PlaybackTarget.PHONE,
              onClick = {
                target = PlaybackTarget.PHONE
                sendPhoneAction("request_state")
              }
            )
          }

          val rep = if (activeState.isActive) activeState.repeatPerAyah else selectedRepeat
          val repLabel = if (rep == 0) "×∞" else "×$rep"
          SmallChip(label = repLabel, accent = rep != 1) { cycleRepeat() }
        }

        if (activeState.isActive) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(
              text = "${activeState.surahNumber}. ${activeState.surahName}",
              color = WatchPalette.TextPrimary,
              fontFamily = BodyFontFamily,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center
            )

            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "Verset ${activeState.currentAyah}/${activeState.totalAyahs}",
                color = WatchPalette.PrimarySoft,
                fontFamily = BodyFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
              )
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(50))
                  .background(WatchPalette.SurfaceActive)
                  .padding(horizontal = 7.dp, vertical = 1.dp)
              ) {
                Text(
                  text = "Tour #${activeState.loopCount}",
                  color = WatchPalette.Gold,
                  fontFamily = BodyFontFamily,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }

            val statusLabel = when {
              volumeHint != null -> volumeHint!!
              activeState.error != null -> activeState.error
              activeState.isBuffering -> "Chargement…"
              activeState.isPausedForRepeat -> "Répétez…"
              target == PlaybackTarget.PHONE -> "Sur téléphone"
              activeState.source == "offline" -> "Hors-ligne"
              else -> "Wi-Fi montre"
            }
            Text(
              text = statusLabel,
              color = when {
                volumeHint != null -> WatchPalette.Gold
                activeState.error != null -> WatchPalette.DangerText
                else -> WatchPalette.TextSecondary
              },
              fontFamily = BodyFontFamily,
              fontSize = 10.sp,
              maxLines = 1
            )
          }

          // Clean 3-button transport controls
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            CircleControl(label = "⏮", sizeDp = 36) {
              if (target == PlaybackTarget.WATCH) {
                WearQuranPlaybackService.previousAyah(context)
              } else {
                sendPhoneAction("prev")
              }
            }

            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(WatchPalette.Primary)
                .clickable {
                  if (target == PlaybackTarget.WATCH) {
                    WearQuranPlaybackService.togglePlayPause(context)
                  } else {
                    sendPhoneAction("toggle")
                  }
                },
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = if (activeState.isPlaying) "❚❚" else "▶",
                color = WatchPalette.Background,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
              )
            }

            CircleControl(label = "⏭", sizeDp = 36) {
              if (target == PlaybackTarget.WATCH) {
                WearQuranPlaybackService.nextAyah(context)
              } else {
                sendPhoneAction("next")
              }
            }
          }

          // Bottom compact chips: single Volume button (vector icon) + Stop
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            val volLabel = if (target == PlaybackTarget.WATCH) "$watchVolumePct%" else "Tél"
            VolumeChip(label = volLabel) { cycleVolume() }
            SmallChip(label = "Stop", danger = true) {
              if (target == PlaybackTarget.WATCH) {
                WearQuranPlaybackService.stop(context)
              } else {
                sendPhoneAction("stop")
              }
            }
          }
        } else {
          // Idle state
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = if (target == PlaybackTarget.WATCH) "Coran autonome" else "Pilotage téléphone",
              color = WatchPalette.Gold,
              fontFamily = BodyFontFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = if (target == PlaybackTarget.WATCH) {
                if (cachedForReciter.isNotEmpty()) {
                  "${cachedForReciter.size} sourate(s) hors-ligne · Wi-Fi OK"
                } else {
                  "1 tap = boucle infinie (Wi-Fi)"
                }
              } else {
                "Lance la boucle sur le téléphone"
              },
              color = WatchPalette.TextSecondary,
              fontFamily = BodyFontFamily,
              fontSize = 11.sp,
              textAlign = TextAlign.Center
            )
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(34.dp)
                .clip(RoundedCornerShape(50))
                .background(WatchPalette.Primary)
                .clickable { scope.launch { pagerState.animateScrollToPage(1) } },
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "Choisir une sourate",
                color = WatchPalette.Background,
                fontFamily = BodyFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }

            SmallChip(label = "Retour") { onBackToPrayers() }
          }
        }
      }
    } else {
      // Page 1: Scrollable 114-surah list (offline cached pinned at top)
      val orderedCatalog = remember(sortByShortest) {
        WearQuranCatalog.sortedSurahs(sortByShortest)
      }
      val offlineList = remember(cachedForReciter, orderedCatalog) {
        orderedCatalog.filter { it.number in cachedForReciter }
      }

      ScalingLazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .background(WatchPalette.Background),
        autoCentering = null,
        contentPadding = PaddingValues(top = 28.dp, bottom = 30.dp, start = 12.dp, end = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        item {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Surface)
              .border(1.dp, WatchPalette.Gold.copy(alpha = 0.4f), RoundedCornerShape(50))
              .clickable { selectedReciterIdx = (selectedReciterIdx + 1) % WearQuranCatalog.RECITERS.size }
              .padding(horizontal = 12.dp, vertical = 5.dp)
          ) {
            Text(
              text = "Récitateur : ${reciter.shortName}",
              color = WatchPalette.Gold,
              fontFamily = BodyFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }

        item {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(if (sortByShortest) WatchPalette.SurfaceActive else WatchPalette.Surface)
              .border(
                1.dp,
                if (sortByShortest) WatchPalette.Primary else WatchPalette.BorderSubtle,
                RoundedCornerShape(50)
              )
              .clickable { sortByShortest = !sortByShortest }
              .padding(horizontal = 12.dp, vertical = 5.dp)
          ) {
            Text(
              text = if (sortByShortest) "Tri : Plus facile (3v→286v)" else "Tri : Ordre 1→114",
              color = if (sortByShortest) WatchPalette.PrimarySoft else WatchPalette.TextSecondary,
              fontFamily = BodyFontFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }

        if (offlineList.isNotEmpty()) {
          item {
            Text(
              text = "Sur la montre (hors-ligne)",
              color = WatchPalette.PrimarySoft,
              fontFamily = BodyFontFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(top = 4.dp)
            )
          }
          items(offlineList, key = { "offline_${it.number}" }) { surah ->
            SurahWatchRow(
              surah = surah,
              isOffline = true,
              isPlaying = activeState.isActive && activeState.surahNumber == surah.number,
              onClick = { launchSurah(surah) }
            )
          }
        }

        item {
          Text(
            text = if (sortByShortest) "114 sourates (par facilité)" else "114 sourates",
            color = WatchPalette.TextSecondary,
            fontFamily = BodyFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp)
          )
        }

        items(orderedCatalog, key = { "all_${it.number}" }) { surah ->
          SurahWatchRow(
            surah = surah,
            isOffline = surah.number in cachedForReciter,
            isPlaying = activeState.isActive && activeState.surahNumber == surah.number,
            onClick = { launchSurah(surah) }
          )
        }
      }
    }
  }
}

@Composable
private fun TogglePill(label: String, selected: Boolean, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(if (selected) WatchPalette.Primary else WatchPalette.Surface)
      .clickable(onClick = onClick)
      .padding(horizontal = 11.dp, vertical = 4.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = label,
      color = if (selected) WatchPalette.Background else WatchPalette.TextSecondary,
      fontFamily = BodyFontFamily,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold
    )
  }
}

@Composable
private fun CircleControl(label: String, sizeDp: Int, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .size(sizeDp.dp)
      .clip(CircleShape)
      .background(WatchPalette.Surface)
      .border(1.dp, WatchPalette.BorderSubtle, CircleShape)
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = label,
      color = WatchPalette.TextPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold
    )
  }
}

@Composable
private fun SmallChip(
  label: String,
  accent: Boolean = false,
  danger: Boolean = false,
  onClick: () -> Unit
) {
  val bg = when {
    danger -> WatchPalette.DangerSurface
    accent -> WatchPalette.SurfaceActive
    else -> WatchPalette.Surface
  }
  val txt = when {
    danger -> WatchPalette.DangerText
    accent -> WatchPalette.PrimarySoft
    else -> WatchPalette.TextSecondary
  }
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(bg)
      .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(50))
      .clickable(onClick = onClick)
      .padding(horizontal = 9.dp, vertical = 4.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = label,
      color = txt,
      fontFamily = BodyFontFamily,
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun VolumeChip(
  label: String,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(WatchPalette.SurfaceActive)
      .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(50))
      .clickable(onClick = onClick)
      .padding(horizontal = 9.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    SpeakerIcon(tint = WatchPalette.PrimarySoft, modifier = Modifier.size(12.dp))
    Text(
      text = label,
      color = WatchPalette.PrimarySoft,
      fontFamily = BodyFontFamily,
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun SpeakerIcon(
  tint: Color,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
      moveTo(w * 0.12f, h * 0.36f)
      lineTo(w * 0.32f, h * 0.36f)
      lineTo(w * 0.56f, h * 0.14f)
      lineTo(w * 0.56f, h * 0.86f)
      lineTo(w * 0.32f, h * 0.64f)
      lineTo(w * 0.12f, h * 0.64f)
      close()
    }
    drawPath(path = path, color = tint)
    drawArc(
      color = tint,
      startAngle = -45f,
      sweepAngle = 90f,
      useCenter = false,
      topLeft = Offset(w * 0.42f, h * 0.28f),
      size = Size(w * 0.34f, h * 0.44f),
      style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
    )
    drawArc(
      color = tint,
      startAngle = -50f,
      sweepAngle = 100f,
      useCenter = false,
      topLeft = Offset(w * 0.48f, h * 0.14f),
      size = Size(w * 0.48f, h * 0.72f),
      style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
    )
  }
}

@Composable
private fun SurahWatchRow(
  surah: WearSurahInfo,
  isOffline: Boolean,
  isPlaying: Boolean,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(if (isPlaying) WatchPalette.SurfaceActive else WatchPalette.Surface)
      .border(
        1.dp,
        if (isPlaying) WatchPalette.Primary else WatchPalette.BorderSubtle,
        RoundedCornerShape(14.dp)
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
      Text(
        text = "${surah.number}",
        color = WatchPalette.Gold,
        fontFamily = BodyFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = surah.name,
        color = WatchPalette.TextPrimary,
        fontFamily = BodyFontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }

    Text(
      text = if (isOffline) "● ${surah.ayahCount}v" else "${surah.ayahCount}v",
      color = if (isOffline) WatchPalette.Primary else WatchPalette.TextSecondary,
      fontFamily = BodyFontFamily,
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium
    )
  }
}
