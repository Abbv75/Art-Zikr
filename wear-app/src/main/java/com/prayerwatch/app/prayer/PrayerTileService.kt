package com.prayerwatch.app.prayer

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.data.WatchStorage

class PrayerTileService : TileService() {

  override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
    return CallbackToFutureAdapter.getFuture { completer ->
      val payload = WatchStorage.loadPrayerPayload(this)
      val next = payload?.let { PrayerScheduleHelper.findNextPrayer(it.days) }

      val titleText = next?.entry?.name ?: "Prières"
      val timeText = next?.entry?.timeLabel ?: "--:--"
      val subtitleText = if (next != null) {
        "Dans ${PrayerScheduleHelper.formatRemainingShort(next.remainingMs)}"
      } else {
        "Ouvrir l'app mobile"
      }

      val openZikrAction = ActionBuilders.LaunchAction.Builder()
        .setAndroidActivity(
          ActionBuilders.AndroidActivity.Builder()
            .setPackageName(packageName)
            .setClassName(MainActivity::class.java.name)
            .addKeyToExtraMapping(
              MainActivity.EXTRA_ROUTE,
              ActionBuilders.AndroidStringExtra.Builder().setValue(MainActivity.ROUTE_ZIKR).build()
            )
            .build()
        )
        .build()

      val contentColumn = LayoutElementBuilders.Column.Builder()
        .setWidth(expand())
        .addContent(
          Text.Builder(this, titleText)
            .setTypography(Typography.TYPOGRAPHY_TITLE3)
            .setColor(argb(0xFF10B981.toInt()))
            .build()
        )
        .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(4f)).build())
        .addContent(
          Text.Builder(this, timeText)
            .setTypography(Typography.TYPOGRAPHY_DISPLAY1)
            .setColor(argb(0xFFFFFFFF.toInt()))
            .build()
        )
        .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(4f)).build())
        .addContent(
          Text.Builder(this, subtitleText)
            .setTypography(Typography.TYPOGRAPHY_CAPTION1)
            .setColor(argb(0xFF94A3B8.toInt()))
            .build()
        )
        .build()

      val primaryLayout = PrimaryLayout.Builder(requestParams.deviceConfiguration)
        .setResponsiveContentInsetEnabled(true)
        .setContent(contentColumn)
        .setPrimaryChipContent(
          CompactChip.Builder(
            this,
            "Zikiri",
            ModifiersBuilders.Clickable.Builder().setOnClick(openZikrAction).build(),
            requestParams.deviceConfiguration
          )
            .setChipColors(ChipColors(argb(0xFF064E3B.toInt()), argb(0xFF6EE7B7.toInt())))
            .build()
        )
        .build()

      val tile = TileBuilders.Tile.Builder()
        .setResourcesVersion(RESOURCES_VERSION)
        .setFreshnessIntervalMillis(60_000L)
        .setTileTimeline(
          TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
              TimelineBuilders.TimelineEntry.Builder()
                .setLayout(
                  LayoutElementBuilders.Layout.Builder()
                    .setRoot(primaryLayout)
                    .build()
                )
                .build()
            )
            .build()
        )
        .build()

      completer.set(tile)
      "PrayerTileFuture"
    }
  }

  override fun onTileResourcesRequest(
    requestParams: RequestBuilders.ResourcesRequest
  ): ListenableFuture<ResourceBuilders.Resources> {
    return CallbackToFutureAdapter.getFuture { completer ->
      completer.set(
        ResourceBuilders.Resources.Builder()
          .setVersion(RESOURCES_VERSION)
          .build()
      )
      "PrayerTileResourcesFuture"
    }
  }

  companion object {
    private const val RESOURCES_VERSION = "1"
  }
}
