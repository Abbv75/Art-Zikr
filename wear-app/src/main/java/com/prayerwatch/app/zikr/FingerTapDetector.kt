package com.prayerwatch.app.zikr

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.prayerwatch.app.data.TapSensitivity
import kotlin.math.sqrt

/**
 * Pure Kotlin impulse detector that distinguishes crisp finger-tap/pinch micro-impulses
 * from sustained arm movement (walking/swinging).
 */
class FingerTapSignalProcessor(
  sensitivity: TapSensitivity = TapSensitivity.MEDIUM,
  private val debounceMs: Long = 350L,
  private val maxPulseDurationMs: Long = 160L
) {
  private var peakThreshold = thresholdFor(sensitivity)
  private var releaseThreshold = peakThreshold * 0.55f
  private val ambientCeiling = 1.35f

  private var ambientEma = 0f
  private var inPulse = false
  private var waitingForCalm = false
  private var pulseStartMs = 0L
  private var pulseAmbientBaseline = 0f
  private var lastAcceptedTapMs = Long.MIN_VALUE
  private var blankUntilMs = Long.MIN_VALUE
  @Volatile private var pendingSuppressMs = 0L

  fun setSensitivity(sensitivity: TapSensitivity) {
    peakThreshold = thresholdFor(sensitivity)
    releaseThreshold = peakThreshold * 0.55f
  }

  /**
   * Suppresses sensor tap detection for [durationMs] to ignore physical shock from
   * screen touches or the watch's own haptic vibration motor.
   */
  fun suppressFor(durationMs: Long) {
    if (durationMs > pendingSuppressMs) {
      pendingSuppressMs = durationMs
    }
  }

  fun reset() {
    ambientEma = 0f
    inPulse = false
    waitingForCalm = false
    pulseStartMs = 0L
    pulseAmbientBaseline = 0f
    lastAcceptedTapMs = Long.MIN_VALUE
    blankUntilMs = Long.MIN_VALUE
    pendingSuppressMs = 0L
  }

  fun onSample(ax: Float, ay: Float, az: Float, timestampMs: Long): Boolean {
    val requestedSuppress = pendingSuppressMs
    if (requestedSuppress > 0L) {
      pendingSuppressMs = 0L
      val candidateUntil = timestampMs + requestedSuppress
      if (blankUntilMs == Long.MIN_VALUE || candidateUntil > blankUntilMs) {
        blankUntilMs = candidateUntil
      }
      inPulse = false
      waitingForCalm = false
    }

    if (blankUntilMs != Long.MIN_VALUE && timestampMs < blankUntilMs) {
      return false
    }

    val mag = sqrt(ax * ax + ay * ay + az * az)
    val prevAmbient = ambientEma
    ambientEma = 0.90f * ambientEma + 0.10f * mag
    var detected = false

    if (waitingForCalm) {
      if (mag <= releaseThreshold) {
        waitingForCalm = false
      }
      return false
    }

    if (!inPulse) {
      if (mag >= peakThreshold) {
        inPulse = true
        pulseStartMs = timestampMs
        pulseAmbientBaseline = prevAmbient
      }
    } else {
      val duration = timestampMs - pulseStartMs
      if (duration > maxPulseDurationMs) {
        // Sustained motion rather than a crisp finger tap; wait until motion settles before arming again.
        inPulse = false
        waitingForCalm = true
      } else if (mag <= releaseThreshold) {
        inPulse = false
        val notWalking = pulseAmbientBaseline <= ambientCeiling
        val debounced = lastAcceptedTapMs == Long.MIN_VALUE || (timestampMs - lastAcceptedTapMs) >= debounceMs
        if (notWalking && debounced) {
          lastAcceptedTapMs = timestampMs
          detected = true
        }
      }
    }

    return detected
  }

  companion object {
    fun thresholdFor(sensitivity: TapSensitivity): Float = when (sensitivity) {
      TapSensitivity.LOW -> 0.95f
      TapSensitivity.MEDIUM -> 0.55f
      TapSensitivity.HIGH -> 0.32f
    }
  }
}

class FingerTapSensorController(
  context: Context,
  initialSensitivity: TapSensitivity,
  private val onTapDetected: () -> Unit
) : SensorEventListener {

  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  // Linear acceleration uses gyro+accel fusion so gravity cancels out at any watch orientation (vertical or horizontal).
  private val linearSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
  private val fallbackAccel: Sensor? =
    if (linearSensor == null) sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null

  private val processor = FingerTapSignalProcessor(initialSensitivity)
  private val gravity = FloatArray(3)
  private var gravityInitialized = false
  private var isListening = false

  fun setSensitivity(sensitivity: TapSensitivity) {
    processor.setSensitivity(sensitivity)
  }

  fun suppressFor(durationMs: Long) {
    processor.suppressFor(durationMs)
  }

  fun start(): Boolean {
    if (isListening) return true
    val targetSensor = linearSensor ?: fallbackAccel ?: return false
    processor.reset()
    gravity.fill(0f)
    gravityInitialized = false
    isListening = sensorManager.registerListener(this, targetSensor, 10_000)
    return isListening
  }

  fun stop() {
    if (!isListening) return
    sensorManager.unregisterListener(this)
    isListening = false
  }

  override fun onSensorChanged(event: SensorEvent) {
    val tsMs = event.timestamp / 1_000_000L
    val (ax, ay, az) = if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
      Triple(event.values[0], event.values[1], event.values[2])
    } else {
      if (!gravityInitialized) {
        gravity[0] = event.values[0]
        gravity[1] = event.values[1]
        gravity[2] = event.values[2]
        gravityInitialized = true
        return
      }
      val alpha = 0.65f
      gravity[0] = alpha * gravity[0] + (1 - alpha) * event.values[0]
      gravity[1] = alpha * gravity[1] + (1 - alpha) * event.values[1]
      gravity[2] = alpha * gravity[2] + (1 - alpha) * event.values[2]
      Triple(
        event.values[0] - gravity[0],
        event.values[1] - gravity[1],
        event.values[2] - gravity[2]
      )
    }

    if (processor.onSample(ax, ay, az, tsMs)) {
      onTapDetected()
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
