package com.prayerwatch.app.fasting

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class ActiveFastingAlert {
  data class EvePrompt(
    val targetDateIso: String,
    val dateLabel: String,
    val fajrTime: String?,
    val maghribTime: String?,
    val snoozeMinutes: Int
  ) : ActiveFastingAlert()

  data class Milestone(
    val targetDateIso: String,
    val type: FastingMilestoneType,
    val fajrTime: String,
    val maghribTime: String,
    val suhoorMinutes: Int
  ) : ActiveFastingAlert()
}

object FastingAlertStateStore {
  private val _activeAlert = MutableStateFlow<ActiveFastingAlert?>(null)
  val activeAlert: StateFlow<ActiveFastingAlert?> = _activeAlert.asStateFlow()

  fun show(alert: ActiveFastingAlert) {
    _activeAlert.value = alert
  }

  fun clear() {
    _activeAlert.value = null
  }
}
