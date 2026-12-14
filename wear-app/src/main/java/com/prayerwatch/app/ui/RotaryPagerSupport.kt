package com.prayerwatch.app.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import kotlinx.coroutines.launch

/**
 * Enables Galaxy Watch circular touch-bezel / rotary crown scrolling between
 * VerticalPager pages (and inside an optional ScalingLazyColumn on page 1).
 */
fun Modifier.wearRotaryVerticalPager(
  pagerState: PagerState,
  nestedListState: ScalingLazyListState? = null,
  thresholdPx: Float = 48f
): Modifier = composed {
  val focusRequester = remember { FocusRequester() }
  val coroutineScope = rememberCoroutineScope()
  var rotaryAccum by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(Unit) {
    focusRequester.requestFocus()
  }

  LaunchedEffect(pagerState.currentPage) {
    rotaryAccum = 0f
  }

  this
    .focusRequester(focusRequester)
    .focusable()
    .onRotaryScrollEvent { event ->
      val delta = event.verticalScrollPixels
      coroutineScope.launch {
        if (pagerState.currentPage == 1 && nestedListState != null) {
          if (delta > 0f) {
            rotaryAccum = 0f
            nestedListState.scrollBy(delta)
            return@launch
          }
          if (delta < 0f && nestedListState.canScrollBackward) {
            rotaryAccum = 0f
            nestedListState.scrollBy(delta)
            return@launch
          }
        }

        // Reset accumulator if direction flips
        if ((delta > 0f && rotaryAccum < 0f) || (delta < 0f && rotaryAccum > 0f)) {
          rotaryAccum = 0f
        }
        rotaryAccum += delta

        if (rotaryAccum >= thresholdPx && pagerState.currentPage == 0 && !pagerState.isScrollInProgress) {
          rotaryAccum = 0f
          pagerState.animateScrollToPage(1)
        } else if (rotaryAccum <= -thresholdPx && pagerState.currentPage == 1 && !pagerState.isScrollInProgress) {
          rotaryAccum = 0f
          pagerState.animateScrollToPage(0)
        }
      }
      true
    }
}
