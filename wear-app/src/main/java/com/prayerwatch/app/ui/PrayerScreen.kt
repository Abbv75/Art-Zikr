package com.prayerwatch.app.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Text
import com.prayerwatch.app.data.PrayerSchedulePayload
import com.prayerwatch.app.prayer.PrayerScheduleHelper
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.DisplayNumeralFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette
import kotlinx.coroutines.launch

@Composable
private fun SmallCrescentIcon(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(15.dp)) {
    val r = size.minDimension / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    drawCircle(color = WatchPalette.Gold, radius = r, center = center)
    drawCircle(
      color = WatchPalette.Background,
      radius = r * 0.80f,
      center = Offset(center.x + r * 0.36f, center.y - r * 0.18f)
    )
  }
}

@Composable
private fun HomeChevronHint(tint: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(width = 14.dp, height = 7.dp)) {
    val path = Path().apply {
      moveTo(0f, 0f)
      lineTo(size.width / 2f, size.height)
      lineTo(size.width, 0f)
    }
    drawPath(
      path = path,
      color = tint,
      style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
  }
}

@Composable
fun PrayerScreen(
  payload: PrayerSchedulePayload?,
  onOpenZikr: () -> Unit
) {
  val today = PrayerScheduleHelper.findDaySchedule(payload)
  val next = payload?.let { PrayerScheduleHelper.findNextPrayer(it.days) }
  val pagerState = rememberPagerState(pageCount = { 2 })
  val listState = rememberScalingLazyListState()
  val coroutineScope = rememberCoroutineScope()

  BackHandler(enabled = pagerState.currentPage > 0) {
    coroutineScope.launch { pagerState.animateScrollToPage(0) }
  }

  VerticalPager(
    state = pagerState,
    modifier = Modifier
      .fillMaxSize()
      .background(WatchPalette.Background)
      .wearRotaryVerticalPager(pagerState = pagerState, nestedListState = listState)
  ) { page ->
    if (page == 0) {
      // Page 0: Next prayer summary, time, countdown, and Zikiri Meter CTA
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(top = 28.dp, bottom = 12.dp, start = 18.dp, end = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          SmallCrescentIcon()
          Text(
            text = payload?.locationLabel ?: "En attente de synchro",
            color = WatchPalette.TextSecondary,
            fontFamily = BodyFontFamily,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
          )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          if (next != null) {
            Text(
              text = next.entry.name,
              color = WatchPalette.Primary,
              fontFamily = BodyFontFamily,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = next.entry.timeLabel,
              style = TextStyle(
                fontFamily = DisplayNumeralFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 40.sp,
                lineHeight = 42.sp,
                fontFeatureSettings = "tnum"
              ),
              color = WatchPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(WatchPalette.SurfaceActive)
                .border(1.dp, WatchPalette.Primary.copy(alpha = 0.35f), RoundedCornerShape(50))
                .padding(horizontal = 11.dp, vertical = 3.dp)
            ) {
              Text(
                text = "Dans ${PrayerScheduleHelper.formatRemainingShort(next.remainingMs)}",
                color = WatchPalette.PrimarySoft,
                fontFamily = BodyFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          } else {
            Text(
              text = "Synchronisez depuis\nl'app téléphone",
              color = WatchPalette.TextPrimary,
              fontFamily = BodyFontFamily,
              fontSize = 13.sp,
              textAlign = TextAlign.Center
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(0.84f)
              .height(36.dp)
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Primary)
              .clickable(onClick = onOpenZikr),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "✦  Zikiri Meter",
              color = WatchPalette.Background,
              fontFamily = BodyFontFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
          }
          HomeChevronHint(
            tint = WatchPalette.TextSecondary.copy(alpha = 0.65f),
            modifier = Modifier.clickable {
              coroutineScope.launch { pagerState.animateScrollToPage(1) }
            }
          )
        }
      }
    } else {
      // Page 1 (scrolled down): Today's full prayer schedule
      ScalingLazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .background(WatchPalette.Background),
        autoCentering = null,
        contentPadding = PaddingValues(top = 28.dp, bottom = 28.dp, start = 14.dp, end = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        item {
          Text(
            text = "Prières du jour",
            color = WatchPalette.Gold,
            fontFamily = BodyFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
              .clickable { coroutineScope.launch { pagerState.animateScrollToPage(0) } }
              .padding(bottom = 2.dp)
          )
        }

        if (today != null) {
          items(today.orderedEntries()) { entry ->
            val isNext = next?.entry?.name == entry.name && next.date == today.date
            Row(
              modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (isNext) WatchPalette.SurfaceActive else WatchPalette.Surface)
                .border(
                  width = 1.dp,
                  color = if (isNext) WatchPalette.Primary.copy(alpha = 0.5f) else WatchPalette.BorderSubtle,
                  shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = entry.name,
                color = if (isNext) WatchPalette.PrimarySoft else WatchPalette.TextPrimary,
                fontFamily = BodyFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = entry.timeLabel,
                style = TextStyle(
                  fontFamily = DisplayNumeralFontFamily,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 14.sp,
                  fontFeatureSettings = "tnum"
                ),
                color = if (isNext) WatchPalette.Gold else WatchPalette.TextPrimary
              )
            }
          }
        } else {
          item {
            Text(
              text = "Aucun horaire en cache",
              color = WatchPalette.TextSecondary,
              fontFamily = BodyFontFamily,
              fontSize = 12.sp,
              textAlign = TextAlign.Center
            )
          }
        }
      }
    }
  }
}
