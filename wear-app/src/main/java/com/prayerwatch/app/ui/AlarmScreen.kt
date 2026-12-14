package com.prayerwatch.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.prayerwatch.app.prayer.WakeAlarmState
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.DisplayNumeralFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette

@Composable
fun AlarmScreen(
  alarm: WakeAlarmState,
  onDismiss: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(WatchPalette.Background),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
      drawCircle(
        color = WatchPalette.Gold.copy(alpha = 0.65f),
        style = Stroke(width = 3.dp.toPx())
      )
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 22.dp, vertical = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Canvas(modifier = Modifier.size(26.dp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = WatchPalette.Gold, radius = r, center = c)
        drawCircle(
          color = WatchPalette.Background,
          radius = r * 0.8f,
          center = Offset(c.x + r * 0.35f, c.y - r * 0.18f)
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Réveil · ${alarm.prayerName}",
        color = WatchPalette.Gold,
        fontFamily = BodyFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
      )
      if (alarm.prayerTime.isNotBlank()) {
        Text(
          text = alarm.prayerTime,
          style = TextStyle(
            fontFamily = DisplayNumeralFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            fontFeatureSettings = "tnum"
          ),
          color = WatchPalette.TextPrimary
        )
      }
      Text(
        text = "Sommeil détecté",
        color = WatchPalette.TextSecondary,
        fontFamily = BodyFontFamily,
        fontSize = 11.sp
      )
      Spacer(modifier = Modifier.height(12.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth(0.84f)
          .height(38.dp)
          .clip(RoundedCornerShape(50))
          .background(WatchPalette.Primary)
          .border(1.dp, WatchPalette.PrimarySoft, RoundedCornerShape(50))
          .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "Je suis réveillé",
          color = WatchPalette.Background,
          fontFamily = BodyFontFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}
