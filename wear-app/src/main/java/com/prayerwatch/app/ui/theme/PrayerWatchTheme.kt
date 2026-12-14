package com.prayerwatch.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.prayerwatch.app.R

object WatchPalette {
  val Background = Color(0xFF030706)
  val Surface = Color(0xFF0D1916)
  val SurfaceMuted = Color(0xFF13221E)
  val SurfaceActive = Color(0xFF11352B)
  val Primary = Color(0xFF34D399)
  val PrimarySoft = Color(0xFF6EE7B7)
  val PrimaryDeep = Color(0xFF052E23)
  val Gold = Color(0xFFF5D08A)
  val TextPrimary = Color(0xFFF8F6F0)
  val TextSecondary = Color(0xFF96B0A7)
  val DangerSurface = Color(0xFF2D1418)
  val DangerText = Color(0xFFFCA5A5)
  val BorderSubtle = Color(0xFF1F3831)
}

@OptIn(ExperimentalTextApi::class)
val DisplayNumeralFontFamily = FontFamily(
  Font(
    resId = R.font.fraunces_semibold,
    weight = FontWeight.Bold,
    variationSettings = FontVariation.Settings(
      FontVariation.weight(700),
      FontVariation.Setting("SOFT", 100f),
      FontVariation.Setting("WONK", 0f),
      FontVariation.Setting("opsz", 72f)
    )
  ),
  Font(
    resId = R.font.fraunces_semibold,
    weight = FontWeight.SemiBold,
    variationSettings = FontVariation.Settings(
      FontVariation.weight(600),
      FontVariation.Setting("SOFT", 100f),
      FontVariation.Setting("WONK", 0f),
      FontVariation.Setting("opsz", 48f)
    )
  )
)

@OptIn(ExperimentalTextApi::class)
val BodyFontFamily = FontFamily(
  Font(
    resId = R.font.plus_jakarta_sans,
    weight = FontWeight.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(450))
  ),
  Font(
    resId = R.font.plus_jakarta_sans,
    weight = FontWeight.Medium,
    variationSettings = FontVariation.Settings(FontVariation.weight(550))
  ),
  Font(
    resId = R.font.plus_jakarta_sans,
    weight = FontWeight.SemiBold,
    variationSettings = FontVariation.Settings(FontVariation.weight(650))
  ),
  Font(
    resId = R.font.plus_jakarta_sans,
    weight = FontWeight.Bold,
    variationSettings = FontVariation.Settings(FontVariation.weight(750))
  )
)
