package com.prayerwatch.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.prayerwatch.app.data.TapSensitivity
import com.prayerwatch.app.data.ZikrItem
import com.prayerwatch.app.ui.theme.BodyFontFamily
import com.prayerwatch.app.ui.theme.DisplayNumeralFontFamily
import com.prayerwatch.app.ui.theme.WatchPalette
import com.prayerwatch.app.zikr.ActiveZikrState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun WatchProgressArc(
  progress: Float,
  isAmbient: Boolean,
  modifier: Modifier = Modifier
) {
  val animatedProgress by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "progressArc"
  )

  Canvas(modifier = modifier.fillMaxSize().padding(6.dp)) {
    val strokeWidth = 4.5.dp.toPx()
    val diameter = size.minDimension - strokeWidth
    val topLeft = Offset(
      (size.width - diameter) / 2f,
      (size.height - diameter) / 2f
    )
    val arcSize = Size(diameter, diameter)
    val startAngle = -52f
    val maxSweep = 284f

    drawArc(
      color = WatchPalette.SurfaceMuted,
      startAngle = startAngle,
      sweepAngle = maxSweep,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    if (animatedProgress > 0.001f) {
      val activeSweep = maxSweep * animatedProgress
      if (isAmbient) {
        drawArc(
          color = Color(0xFF4B6B61),
          startAngle = startAngle,
          sweepAngle = activeSweep,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
      } else {
        drawArc(
          brush = Brush.sweepGradient(
            colors = listOf(WatchPalette.Primary, WatchPalette.PrimarySoft, WatchPalette.Gold, WatchPalette.Primary)
          ),
          startAngle = startAngle,
          sweepAngle = activeSweep,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
      }
    }
  }
}

@Composable
private fun CycleStepDots(
  totalSteps: Int,
  completedSteps: Int,
  isAmbient: Boolean
) {
  val safeTotal = totalSteps.coerceIn(1, 6)

  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically
  ) {
    for (index in 0 until safeTotal) {
      val isCompleted = index < completedSteps
      val isCurrent = index == completedSteps
      val dotSize = if (isCurrent) 11.dp else 9.dp
      val fillColor = when {
        isCompleted -> WatchPalette.Primary
        isCurrent -> WatchPalette.SurfaceActive
        else -> WatchPalette.SurfaceMuted
      }
      val borderColor = when {
        isCompleted -> WatchPalette.PrimarySoft
        isCurrent -> if (isAmbient) Color(0xFF527167) else WatchPalette.Gold
        else -> WatchPalette.BorderSubtle
      }
      Box(
        modifier = Modifier
          .size(dotSize)
          .clip(CircleShape)
          .background(fillColor)
          .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
      )
    }
    if (totalSteps > safeTotal) {
      Text(
        text = "$completedSteps/$totalSteps",
        color = WatchPalette.PrimarySoft,
        fontFamily = BodyFontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
private fun CircleIconButton(
  label: String,
  backgroundColor: Color,
  borderColor: Color,
  onClick: () -> Unit,
  icon: @Composable () -> Unit
) {
  Box(
    modifier = Modifier
      .size(36.dp)
      .clip(CircleShape)
      .background(backgroundColor)
      .border(1.dp, borderColor, CircleShape)
      .clickable(onClick = onClick)
      .semantics { contentDescription = label },
    contentAlignment = Alignment.Center
  ) {
    icon()
  }
}

@Composable
private fun CheckIcon(tint: Color) {
  Canvas(modifier = Modifier.size(16.dp)) {
    val path = Path().apply {
      moveTo(size.width * 0.20f, size.height * 0.52f)
      lineTo(size.width * 0.42f, size.height * 0.74f)
      lineTo(size.width * 0.82f, size.height * 0.28f)
    }
    drawPath(
      path = path,
      color = tint,
      style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
  }
}

@Composable
private fun ResetIcon(tint: Color) {
  Canvas(modifier = Modifier.size(16.dp)) {
    val pad = size.width * 0.18f
    val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
    drawArc(
      color = tint,
      startAngle = -45f,
      sweepAngle = 275f,
      useCenter = false,
      topLeft = Offset(pad, pad),
      size = arcSize,
      style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
    )
    val tipX = size.width * 0.78f
    val tipY = size.height * 0.26f
    val arrow = Path().apply {
      moveTo(tipX - size.width * 0.16f, tipY - size.height * 0.04f)
      lineTo(tipX, tipY)
      lineTo(tipX + size.width * 0.03f, tipY + size.height * 0.16f)
    }
    drawPath(
      path = arrow,
      color = tint,
      style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
  }
}

@Composable
private fun PlayIcon(tint: Color) {
  Canvas(modifier = Modifier.size(15.dp)) {
    val path = Path().apply {
      moveTo(size.width * 0.30f, size.height * 0.20f)
      lineTo(size.width * 0.82f, size.height * 0.50f)
      lineTo(size.width * 0.30f, size.height * 0.80f)
      close()
    }
    drawPath(path = path, color = tint)
  }
}

@Composable
private fun CrescentIcon(tint: Color, cutColor: Color, modifier: Modifier = Modifier.size(16.dp)) {
  Canvas(modifier = modifier) {
    val r = size.minDimension / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    drawCircle(color = tint, radius = r, center = center)
    drawCircle(
      color = cutColor,
      radius = r * 0.80f,
      center = Offset(center.x + r * 0.36f, center.y - r * 0.18f)
    )
  }
}

@Composable
private fun ChevronDownHint(tint: Color) {
  Canvas(modifier = Modifier.size(width = 14.dp, height = 7.dp)) {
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
private fun SettingsPillRow(
  title: String,
  value: String,
  highlighted: Boolean,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth(0.90f)
      .clip(RoundedCornerShape(14.dp))
      .background(if (highlighted) WatchPalette.SurfaceActive else WatchPalette.Surface)
      .border(
        width = 1.dp,
        color = if (highlighted) WatchPalette.Primary.copy(alpha = 0.45f) else WatchPalette.BorderSubtle,
        shape = RoundedCornerShape(14.dp)
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = title,
      color = WatchPalette.TextPrimary,
      fontFamily = BodyFontFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium
    )
    Text(
      text = value,
      color = if (highlighted) WatchPalette.PrimarySoft else WatchPalette.Gold,
      fontFamily = BodyFontFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold
    )
  }
}

@Composable
private fun WatchSensitivitySlider(
  level: Int,
  onLevelChange: (Int) -> Unit
) {
  var trackWidthPx by remember { mutableIntStateOf(1) }
  val density = LocalDensity.current
  val fraction = ((level - TapSensitivity.MIN) / (TapSensitivity.MAX - TapSensitivity.MIN).toFloat())
    .coerceIn(0f, 1f)

  fun levelFromOffsetX(x: Float): Int {
    val ratio = (x / trackWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    return TapSensitivity.clamp(
      (TapSensitivity.MIN + ratio * (TapSensitivity.MAX - TapSensitivity.MIN)).roundToInt()
    )
  }

  Column(
    modifier = Modifier
      .fillMaxWidth(0.92f)
      .clip(RoundedCornerShape(14.dp))
      .background(WatchPalette.Surface)
      .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(14.dp))
      .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "Sensibilité · ${TapSensitivity.labelFor(level)}",
        color = WatchPalette.TextPrimary,
        fontFamily = BodyFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium
      )
      Text(
        text = "$level%",
        color = WatchPalette.Gold,
        fontFamily = BodyFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Box(
        modifier = Modifier
          .size(24.dp)
          .clip(CircleShape)
          .background(WatchPalette.SurfaceMuted)
          .clickable { onLevelChange(TapSensitivity.clamp(level - 5)) },
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "−",
          color = WatchPalette.TextPrimary,
          fontFamily = BodyFontFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )
      }

      Box(
        modifier = Modifier
          .weight(1f)
          .height(26.dp)
          .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              onLevelChange(levelFromOffsetX(offset.x))
            }
          }
          .pointerInput(Unit) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              onLevelChange(levelFromOffsetX(change.position.x))
            }
          },
        contentAlignment = Alignment.CenterStart
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(50))
            .background(WatchPalette.SurfaceMuted)
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(fraction)
              .fillMaxHeight()
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Primary)
          )
        }
        val thumbSizePx = with(density) { 14.dp.toPx() }
        val maxOffsetPx = (trackWidthPx - thumbSizePx).coerceAtLeast(0f)
        Box(
          modifier = Modifier
            .offset { IntOffset((fraction * maxOffsetPx).roundToInt(), 0) }
            .size(14.dp)
            .clip(CircleShape)
            .background(WatchPalette.Gold)
            .border(1.5.dp, WatchPalette.Background, CircleShape)
        )
      }

      Box(
        modifier = Modifier
          .size(24.dp)
          .clip(CircleShape)
          .background(WatchPalette.SurfaceMuted)
          .clickable { onLevelChange(TapSensitivity.clamp(level + 5)) },
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "+",
          color = WatchPalette.TextPrimary,
          fontFamily = BodyFontFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
fun ZikrScreen(
  state: ActiveZikrState,
  isAmbient: Boolean,
  onStartSession: () -> Unit,
  onStopAndSave: () -> Unit,
  onFinishToHome: () -> Unit,
  onReset: () -> Unit,
  onTouchTap: () -> Unit,
  onToggleSensor: () -> Unit,
  onSensitivityChanged: (Int) -> Unit,
  onTestModeChanged: (Boolean) -> Unit,
  onResetTestCounter: () -> Unit,
  onSelectZikr: (ZikrItem) -> Unit,
  onOpenPrayers: () -> Unit
) {
  val pagerState = rememberPagerState(pageCount = { 2 })
  val coroutineScope = rememberCoroutineScope()

  LaunchedEffect(pagerState.currentPage, state.isCompleted) {
    onTestModeChanged(pagerState.currentPage == 1 && !state.isCompleted)
  }

  DisposableEffect(Unit) {
    onDispose {
      onTestModeChanged(false)
    }
  }

  BackHandler {
    when {
      state.isCompleted -> onFinishToHome()
      pagerState.currentPage > 0 -> coroutineScope.launch { pagerState.animateScrollToPage(0) }
      else -> onOpenPrayers()
    }
  }

  if (state.isCompleted) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(WatchPalette.Background),
      contentAlignment = Alignment.Center
    ) {
      WatchProgressArc(progress = 1f, isAmbient = false)
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        CrescentIcon(
          tint = WatchPalette.Gold,
          cutColor = WatchPalette.Background,
          modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        CycleStepDots(
          totalSteps = state.steps.size,
          completedSteps = state.steps.size,
          isAmbient = false
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Félicitations",
          color = WatchPalette.Gold,
          fontFamily = DisplayNumeralFontFamily,
          fontSize = 21.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        )
        Text(
          text = "${state.totalCount} dhikr accomplis",
          color = WatchPalette.TextPrimary,
          fontFamily = BodyFontFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
          modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(WatchPalette.Primary)
            .clickable(onClick = onFinishToHome)
            .padding(horizontal = 16.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Retour à l'accueil",
            color = WatchPalette.Background,
            fontFamily = BodyFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
          text = "Double-tap pour valider",
          color = WatchPalette.TextSecondary,
          fontFamily = BodyFontFamily,
          fontSize = 9.5.sp
        )
      }
    }
    return
  }

  val progress = if (state.target > 0) {
    state.count.toFloat() / state.target.toFloat()
  } else {
    0f
  }

  if (isAmbient) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(WatchPalette.Background),
      contentAlignment = Alignment.Center
    ) {
      if (state.target > 0) {
        WatchProgressArc(progress = progress, isAmbient = true)
      }
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = state.zikrLabel,
          color = WatchPalette.TextSecondary,
          fontFamily = BodyFontFamily,
          fontSize = 12.sp
        )
        Text(
          text = state.count.toString(),
          style = TextStyle(
            fontFamily = DisplayNumeralFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 52.sp,
            fontFeatureSettings = "tnum"
          ),
          color = WatchPalette.TextPrimary
        )
        if (state.target > 0) {
          Spacer(modifier = Modifier.height(4.dp))
          CycleStepDots(
            totalSteps = state.steps.size,
            completedSteps = state.completedCycles,
            isAmbient = true
          )
          Spacer(modifier = Modifier.height(3.dp))
          Text(
            text = "Total ${state.totalCount}",
            color = WatchPalette.TextSecondary,
            fontFamily = BodyFontFamily,
            fontSize = 10.sp
          )
        }
      }
    }
    return
  }

  val interactionSource = remember { MutableInteractionSource() }

  VerticalPager(
    state = pagerState,
    modifier = Modifier
      .fillMaxSize()
      .background(WatchPalette.Background)
      .wearRotaryVerticalPager(pagerState = pagerState)
  ) { page ->
    if (page == 0) {
      // Page 0: Pure, uncluttered counter screen with icon-only bottom controls
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clickable(
            interactionSource = interactionSource,
            indication = null
          ) {
            if (!state.sessionActive) {
              onStartSession()
            }
            onTouchTap()
          },
        contentAlignment = Alignment.Center
      ) {
        if (state.target > 0) {
          WatchProgressArc(progress = progress, isAmbient = false)
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(top = 26.dp, bottom = 14.dp, start = 20.dp, end = 20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Surface)
              .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(50))
              .clickable {
                if (state.steps.isNotEmpty()) {
                  val next = state.steps[(state.currentStepIndex + 1) % state.steps.size]
                  onSelectZikr(next)
                }
              }
              .padding(horizontal = 12.dp, vertical = 4.dp)
          ) {
            Text(
              text = "${state.zikrLabel} · ${state.zikrArabic}",
              color = WatchPalette.Gold,
              fontFamily = BodyFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(
              targetState = state.count,
              transitionSpec = {
                (fadeIn(tween(110)) + scaleIn(initialScale = 0.88f, animationSpec = tween(130)))
                  .togetherWith(fadeOut(tween(80)))
              },
              label = "counterNumeral"
            ) { animatedCount ->
              Text(
                text = animatedCount.toString(),
                style = TextStyle(
                  fontFamily = DisplayNumeralFontFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 54.sp,
                  lineHeight = 56.sp,
                  fontFeatureSettings = "tnum"
                ),
                color = WatchPalette.TextPrimary
              )
            }

            Spacer(modifier = Modifier.height(2.dp))
            if (state.target > 0) {
              CycleStepDots(
                totalSteps = state.steps.size,
                completedSteps = state.completedCycles,
                isAmbient = false
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = if (state.sessionActive || state.totalCount > 0) {
                  "${state.count} / ${state.target}  •  Total ${state.totalCount}"
                } else {
                  "Touchez ou triple-tap"
                },
                color = if (state.sessionActive) WatchPalette.TextSecondary else WatchPalette.PrimarySoft,
                fontFamily = BodyFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
              )
            }
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (state.totalCount > 0 || state.completedCycles > 0) {
                CircleIconButton(
                  label = "Sauver",
                  backgroundColor = WatchPalette.Primary,
                  borderColor = WatchPalette.PrimarySoft,
                  onClick = onStopAndSave
                ) {
                  CheckIcon(tint = WatchPalette.Background)
                }
                CircleIconButton(
                  label = "Reset",
                  backgroundColor = WatchPalette.DangerSurface,
                  borderColor = WatchPalette.DangerText.copy(alpha = 0.45f),
                  onClick = onReset
                ) {
                  ResetIcon(tint = WatchPalette.DangerText)
                }
              } else {
                if (!state.sessionActive) {
                  CircleIconButton(
                    label = "Démarrer",
                    backgroundColor = WatchPalette.Primary,
                    borderColor = WatchPalette.PrimarySoft,
                    onClick = onStartSession
                  ) {
                    PlayIcon(tint = WatchPalette.Background)
                  }
                }
                CircleIconButton(
                  label = "Prières",
                  backgroundColor = WatchPalette.Surface,
                  borderColor = WatchPalette.BorderSubtle,
                  onClick = onOpenPrayers
                ) {
                  CrescentIcon(
                    tint = WatchPalette.Gold,
                    cutColor = WatchPalette.Surface,
                    modifier = Modifier.size(15.dp)
                  )
                }
              }
            }
            ChevronDownHint(tint = WatchPalette.TextSecondary.copy(alpha = 0.6f))
          }
        }
      }
    } else {
      // Page 1 (scrolled down): Finger sensor slider & live tap tester
      var flashTest by remember { mutableStateOf(false) }
      LaunchedEffect(state.lastTestTapAt) {
        if (state.lastTestTapAt > 0L) {
          flashTest = true
          delay(650L)
          flashTest = false
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        SettingsPillRow(
          title = "Tap du doigt",
          value = if (state.sensorEnabled) "ON" else "OFF",
          highlighted = state.sensorEnabled,
          onClick = onToggleSensor
        )
        Spacer(modifier = Modifier.height(6.dp))
        WatchSensitivitySlider(
          level = state.sensitivity,
          onLevelChange = onSensitivityChanged
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth(0.92f)
            .clip(RoundedCornerShape(12.dp))
            .background(
              when {
                !state.sensorEnabled -> WatchPalette.Surface
                flashTest -> WatchPalette.Primary.copy(alpha = 0.24f)
                else -> WatchPalette.SurfaceActive
              }
            )
            .border(
              width = 1.dp,
              color = when {
                !state.sensorEnabled -> WatchPalette.BorderSubtle
                flashTest -> WatchPalette.PrimarySoft
                else -> WatchPalette.Primary.copy(alpha = 0.35f)
              },
              shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onResetTestCounter)
            .padding(horizontal = 12.dp, vertical = 7.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = when {
              !state.sensorEnabled -> "Capteur désactivé"
              flashTest -> "Tap détecté !"
              else -> "Test · Tapez des doigts"
            },
            color = when {
              !state.sensorEnabled -> WatchPalette.TextSecondary
              flashTest -> WatchPalette.PrimarySoft
              else -> WatchPalette.TextPrimary
            },
            fontFamily = BodyFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = if (state.sensorEnabled) "${state.testTapCount}" else "--",
            color = if (flashTest) WatchPalette.PrimarySoft else WatchPalette.Gold,
            fontFamily = BodyFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Surface)
              .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(50))
              .clickable { coroutineScope.launch { pagerState.animateScrollToPage(0) } }
              .padding(horizontal = 12.dp, vertical = 5.dp)
          ) {
            Text(
              text = "Compteur",
              color = WatchPalette.TextPrimary,
              fontFamily = BodyFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchPalette.Surface)
              .border(1.dp, WatchPalette.BorderSubtle, RoundedCornerShape(50))
              .clickable(onClick = onOpenPrayers)
              .padding(horizontal = 12.dp, vertical = 5.dp)
          ) {
            Text(
              text = "Prières",
              color = WatchPalette.TextSecondary,
              fontFamily = BodyFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }
    }
  }
}
