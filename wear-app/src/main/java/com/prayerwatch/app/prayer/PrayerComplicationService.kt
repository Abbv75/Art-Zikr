package com.prayerwatch.app.prayer

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.data.WatchStorage

class PrayerComplicationService : SuspendingComplicationDataSourceService() {

  override fun getPreviewData(type: ComplicationType): ComplicationData? {
    return buildComplicationData(type, "Dhuhr", "13:15")
  }

  override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
    val payload = WatchStorage.loadPrayerPayload(this)
    val next = payload?.let { PrayerScheduleHelper.findNextPrayer(it.days) }
    val name = next?.entry?.name ?: "Prière"
    val time = next?.entry?.timeLabel ?: "--:--"
    return buildComplicationData(request.complicationType, name, time)
  }

  private fun buildComplicationData(
    type: ComplicationType,
    prayerName: String,
    prayerTime: String
  ): ComplicationData? {
    val tapIntent = PendingIntent.getActivity(
      this,
      10,
      Intent(this, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    return when (type) {
      ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
        text = PlainComplicationText.Builder(prayerTime).build(),
        contentDescription = PlainComplicationText.Builder("$prayerName à $prayerTime").build()
      )
        .setTitle(PlainComplicationText.Builder(prayerName.take(5)).build())
        .setTapAction(tapIntent)
        .build()

      ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
        text = PlainComplicationText.Builder("$prayerName • $prayerTime").build(),
        contentDescription = PlainComplicationText.Builder("Prochaine prière $prayerName à $prayerTime").build()
      )
        .setTapAction(tapIntent)
        .build()

      else -> null
    }
  }
}
