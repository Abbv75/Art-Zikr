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
 * from wrist rotations/flicks (gyroscope veto), gradual arm lifts (jerk filter),
 * violent arm shakes (upper ceiling), and sustained walking.
 */
class FingerTapSignalProcessor(
  sensitivityLevel: Int = TapSensitivity.MEDIUM,
  private var debounceMs: Long = 350L,
  private val maxPulseDurationMs: Long = 135L
) {
  private var peakThreshold = thresholdFor(sensitivityLevel)
  private var releaseThreshold = peakThreshold * 0.55f
  private val ambientCeiling = 1.15f

  private var ambientEma = 0f
  private var gyroEma = 0f
  private var prevMag = 0f
  private var hasPrevSample = false
  private var inPulse = false
  private var waitingForCalm = false
  private var pulseStartMs = 0L
  private var pulseAmbientBaseline = 0f
  private var pulsePeakMag = 0f
  private var pulseMaxRise = 0f
  private var lastAcceptedTapMs = Long.MIN_VALUE
  private var blankUntilMs = Long.MIN_VALUE
  private var gyroVetoUntilMs = Long.MIN_VALUE
  @Volatile private var pendingSuppressMs = 0L

  fun setSensitivity(sensitivityLevel: Int) {
    peakThreshold = thresholdFor(sensitivityLevel)
    releaseThreshold = peakThreshold * 0.55f
  }

  fun setMinDebounceMs(ms: Long) {
    debounceMs = ms.coerceAtLeast(120L)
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
    gyroEma = 0f
    prevMag = 0f
    hasPrevSample = false
    inPulse = false
    waitingForCalm = false
    pulseStartMs = 0L
    pulseAmbientBaseline = 0f
    pulsePeakMag = 0f
    pulseMaxRise = 0f
    lastAcceptedTapMs = Long.MIN_VALUE
    blankUntilMs = Long.MIN_VALUE
    gyroVetoUntilMs = Long.MIN_VALUE
    pendingSuppressMs = 0L
  }

  /**
   * Feeds angular velocity (rad/s) from the gyroscope to veto wrist turns, flicks, and raises.
   * Finger taps produce micro-vibrations (< 0.8 rad/s), whereas wrist gestures exceed 1.6 rad/s.
   */
  fun onGyroSample(gx: Float, gy: Float, gz: Float, timestampMs: Long) {
    val gyroMag = sqrt(gx * gx + gy * gy + gz * gz)
    gyroEma = 0.85f * gyroEma + 0.15f * gyroMag

    if (gyroMag >= GYRO_VETO_RAD_S || gyroEma >= GYRO_AMBIENT_CEILING_RAD_S) {
      val candidateUntil = timestampMs + GYRO_VETO_COOLDOWN_MS
      if (gyroVetoUntilMs == Long.MIN_VALUE || candidateUntil > gyroVetoUntilMs) {
        gyroVetoUntilMs = candidateUntil
      }
      inPulse = false
    }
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

    val mag = sqrt(ax * ax + ay * ay + az * az)
    val rise = if (hasPrevSample) (mag - prevMag).coerceAtLeast(0f) else mag
    prevMag = mag
    hasPrevSample = true

    val prevAmbient = ambientEma
    ambientEma = 0.90f * ambientEma + 0.10f * mag

    if (blankUntilMs != Long.MIN_VALUE && timestampMs < blankUntilMs) {
      inPulse = false
      return false
    }

    if (gyroVetoUntilMs != Long.MIN_VALUE && timestampMs < gyroVetoUntilMs) {
      inPulse = false
      return false
    }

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
        pulsePeakMag = mag
        pulseMaxRise = rise
      }
    } else {
      if (mag > pulsePeakMag) pulsePeakMag = mag
      if (rise > pulseMaxRise) pulseMaxRise = rise

      val duration = timestampMs - pulseStartMs
      if (duration > maxPulseDurationMs) {
        // Sustained motion rather than a crisp finger tap; wait until motion settles before arming again.
        inPulse = false
        waitingForCalm = true
      } else if (mag <= releaseThreshold) {
        inPulse = false
        val notWalking = pulseAmbientBaseline <= ambientCeiling
        val crispTransient = pulseMaxRise >= peakThreshold * MIN_RISE_RATIO
        val withinTapCeiling = pulsePeakMag <= MAX_FINGER_TAP_ACCEL
        val debounced = lastAcceptedTapMs == Long.MIN_VALUE || (timestampMs - lastAcceptedTapMs) >= debounceMs
        if (notWalking && crispTransient && withinTapCeiling && debounced) {
          lastAcceptedTapMs = timestampMs
          detected = true
        }
      }
    }

    return detected
  }

  companion object {
    /** Wrist lift/twist/flick veto threshold in rad/s (~92 deg/s) */
    const val GYRO_VETO_RAD_S = 1.60f
    /** Sustained slow wrist rotation ceiling in rad/s (~54 deg/s) */
    const val GYRO_AMBIENT_CEILING_RAD_S = 0.95f
    /** Cooldown after wrist rotation stops to absorb abrupt deceleration spikes */
    const val GYRO_VETO_COOLDOWN_MS = 280L
    /** Minimum sharp rise relative to threshold to reject slow smooth arm lifts */
    const val MIN_RISE_RATIO = 0.42f
    /** Upper linear acceleration ceiling (m/s^2) to reject hard arm shakes/knocks */
    const val MAX_FINGER_TAP_ACCEL = 9.5f

    fun thresholdFor(sensitivityLevel: Int): Float {
      val s = TapSensitivity.clamp(sensitivityLevel)
      return when {
        s <= TapSensitivity.LOW -> {
          val t = (s - TapSensitivity.MIN) / (TapSensitivity.LOW - TapSensitivity.MIN).toFloat()
          1.15f + (0.95f - 1.15f) * t
        }
        s <= TapSensitivity.MEDIUM -> {
          val t = (s - TapSensitivity.LOW) / (TapSensitivity.MEDIUM - TapSensitivity.LOW).toFloat()
          0.95f + (0.55f - 0.95f) * t
        }
        s <= TapSensitivity.HIGH -> {
          val t = (s - TapSensitivity.MEDIUM) / (TapSensitivity.HIGH - TapSensitivity.MEDIUM).toFloat()
          0.55f + (0.32f - 0.55f) * t
        }
        else -> {
          val t = (s - TapSensitivity.HIGH) / (TapSensitivity.MAX - TapSensitivity.HIGH).toFloat()
          0.32f + (0.22f - 0.32f) * t
        }
      }
    }
  }
}

class FingerTapSensorController(
  context: Context,
  initialSensitivityLevel: Int,
  private val onTapDetected: () -> Unit
) : SensorEventListener {

  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  // Linear acceleration uses gyro+accel fusion so gravity cancels out at any watch orientation (vertical or horizontal).
  private val linearSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
  private val fallbackAccel: Sensor? =
    if (linearSensor == null) sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
  private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

  private val processor = FingerTapSignalProcessor(initialSensitivityLevel)
  private val gravity = FloatArray(3)
  private var gravityInitialized = false
  private var isListening = false

  fun setSensitivity(sensitivityLevel: Int) {
    processor.setSensitivity(sensitivityLevel)
  }

  fun setMinDebounceMs(ms: Long) {
    processor.setMinDebounceMs(ms)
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
    if (isListening && gyroSensor != null) {
      sensorManager.registerListener(this, gyroSensor, 10_000)
    }
    return isListening
  }

  fun stop() {
    if (!isListening) return
    sensorManager.unregisterListener(this)
    isListening = false
  }

  override fun onSensorChanged(event: SensorEvent) {
    val tsMs = event.timestamp / 1_000_000L
    if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
      processor.onGyroSample(event.values[0], event.values[1], event.values[2], tsMs)
      return
    }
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

/**
 * Tracks consecutive finger taps within [maxGapMs] to detect double-tap or triple-tap gestures.
 */
class MultiTapGestureTracker(
  private val maxGapMs: Long = 750L
) {
  private var tapCount = 0
  private var lastTapMs = Long.MIN_VALUE

  fun registerTap(nowMs: Long, requiredTaps: Int): Boolean {
    if (requiredTaps <= 1) {
      reset()
      return true
    }
    if (lastTapMs != Long.MIN_VALUE && (nowMs - lastTapMs) <= maxGapMs) {
      tapCount += 1
    } else {
      tapCount = 1
    }
    lastTapMs = nowMs
    if (tapCount >= requiredTaps) {
      reset()
      return true
    }
    return false
  }

  fun reset() {
    tapCount = 0
    lastTapMs = Long.MIN_VALUE
  }
}
