package com.prayerwatch.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.prayerwatch.app.fasting.ActiveFastingAlert
import com.prayerwatch.app.fasting.FastingMilestoneType
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.DisplayNumeralFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette

@Composable
fun FastingAlertScreen(
  alert: ActiveFastingAlert,
  onConfirmFast: (targetDateIso: String) -> Unit,
  onSkipFast: (targetDateIso: String) -> Unit,
  onSnoozeFast: (targetDateIso: String) -> Unit,
  onDismissMilestone: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(WatchPalette.Background),
    contentAlignment = Alignment.Center
  ) {
    val ringColor = when (alert) {
      is ActiveFastingAlert.EvePrompt -> WatchPalette.Gold.copy(alpha = 0.65f)
      is ActiveFastingAlert.Milestone -> when (alert.type) {
        FastingMilestoneType.MAGHRIB_IFTAR -> WatchPalette.Primary.copy(alpha = 0.75f)
        else -> WatchPalette.Gold.copy(alpha = 0.7f)
      }
    }

    Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
      drawCircle(color = ringColor, style = Stroke(width = 2.4.dp.toPx()))
    }

    when (alert) {
      is ActiveFastingAlert.EvePrompt -> {
        // Cohesive centered circular layout: compact gap between header & buttons
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
        ) {
          Column(
            modifier = Modifier.fillMaxWidth(0.76f),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            CrescentBadge(sizeDp = 16)
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = "Jeûne demain ?",
              color = WatchPalette.Gold,
              fontFamily = BodyFontFamily,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              maxLines = 1
            )
            Text(
              text = alert.dateLabel,
              color = WatchPalette.TextPrimary,
              fontFamily = BodyFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              maxLines = 1
            )
            if (alert.fajrTime != null && alert.maghribTime != null) {
              Text(
                text = "Fajr ${alert.fajrTime} · Maghrib ${alert.maghribTime}",
                color = WatchPalette.TextSecondary,
                fontFamily = BodyFontFamily,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            // Primary CTA near widest chord
            Box(
              modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(34.dp)
                .clip(RoundedCornerShape(50))
                .background(WatchPalette.Primary)
                .clickable { onConfirmFast(alert.targetDateIso) },
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "✓ Je jeûne",
                color = WatchPalette.Background,
                fontFamily = BodyFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            }

            // Secondary row narrower to stay comfortably inside bottom circular curve
            Row(
              modifier = Modifier.fillMaxWidth(0.66f),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Box(
                modifier = Modifier
                  .weight(1f)
                  .height(30.dp)
                  .clip(RoundedCornerShape(50))
                  .background(WatchPalette.DangerSurface)
                  .border(1.dp, WatchPalette.DangerText.copy(alpha = 0.45f), RoundedCornerShape(50))
                  .clickable { onSkipFast(alert.targetDateIso) },
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = "Non",
                  color = WatchPalette.DangerText,
                  fontFamily = BodyFontFamily,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1
                )
              }

              Box(
                modifier = Modifier
                  .weight(1f)
                  .height(30.dp)
                  .clip(RoundedCornerShape(50))
                  .background(WatchPalette.Surface)
                  .border(1.dp, WatchPalette.Gold.copy(alpha = 0.45f), RoundedCornerShape(50))
                  .clickable { onSnoozeFast(alert.targetDateIso) },
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = "+${alert.snoozeMinutes}m",
                  color = WatchPalette.Gold,
                  fontFamily = BodyFontFamily,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1
                )
              }
            }
          }
        }
      }

      is ActiveFastingAlert.Milestone -> {
        val (title, timeDisplay, subtitle, accentColor) = when (alert.type) {
          FastingMilestoneType.SUHOOR -> Quad(
            "Suhoor · -${alert.suhoorMinutes} min",
            alert.fajrTime,
            "Buvez et mangez avant Fajr",
            WatchPalette.Gold
          )
          FastingMilestoneType.FAJR_START -> Quad(
            "Début du jeûne · Fajr",
            alert.fajrTime,
            "Rupture à Maghrib (${alert.maghribTime})",
            WatchPalette.Gold
          )
          FastingMilestoneType.MAGHRIB_IFTAR -> Quad(
            "Rupture · Iftar",
            alert.maghribTime,
            "C'est l'heure — Bismillah !",
            WatchPalette.Primary
          )
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
        ) {
          CrescentBadge(sizeDp = 18)

          Column(
            modifier = Modifier.fillMaxWidth(0.80f),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = title,
              color = accentColor,
              fontFamily = BodyFontFamily,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = timeDisplay,
              style = TextStyle(
                fontFamily = DisplayNumeralFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 34.sp,
                fontFeatureSettings = "tnum"
              ),
              color = WatchPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = subtitle,
              color = WatchPalette.TextSecondary,
              fontFamily = BodyFontFamily,
              fontSize = 10.sp,
              textAlign = TextAlign.Center,
              maxLines = 2
            )
          }

          Box(
            modifier = Modifier
              .fillMaxWidth(0.58f)
              .height(34.dp)
              .clip(RoundedCornerShape(50))
              .background(accentColor)
              .clickable(onClick = onDismissMilestone),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "OK",
              color = WatchPalette.Background,
              fontFamily = BodyFontFamily,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun CrescentBadge(sizeDp: Int = 18) {
  Canvas(modifier = Modifier.size(sizeDp.dp)) {
    val r = size.minDimension / 2f
    val c = Offset(size.width / 2f, size.height / 2f)
    drawCircle(color = WatchPalette.Gold, radius = r, center = c)
    drawCircle(
      color = WatchPalette.Background,
      radius = r * 0.8f,
      center = Offset(c.x + r * 0.35f, c.y - r * 0.18f)
    )
  }
}
