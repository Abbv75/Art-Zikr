import Foundation

/// Pure impulse detector distinguishing crisp finger-tap / pinch micro-impulses from wrist rotations/flicks
/// (gyroscope veto), gradual arm lifts (jerk filter), violent shakes (upper ceiling) and walking.
///
/// Input units: linear acceleration in **m/s²**, angular velocity in **rad/s**, timestamps in **ms**.
/// (CoreMotion reports `userAcceleration` in g — convert with `FingerTapSignalProcessor.gToMetersPerSecondSquared`.)
struct FingerTapSignalProcessor {
    static let gToMetersPerSecondSquared: Float = 9.80665

    /// Wrist lift/twist/flick veto threshold in rad/s (~92 deg/s).
    static let gyroVetoRadS: Float = 1.60
    /// Sustained slow wrist rotation ceiling in rad/s (~54 deg/s).
    static let gyroAmbientCeilingRadS: Float = 0.95
    /// Cooldown after wrist rotation stops, to absorb abrupt deceleration spikes.
    static let gyroVetoCooldownMs: Int64 = 280
    /// Minimum sharp rise relative to the threshold to reject slow smooth arm lifts.
    static let minRiseRatio: Float = 0.42
    /// Upper linear acceleration ceiling (m/s²) to reject hard arm shakes / knocks.
    static let maxFingerTapAccel: Float = 9.5

    private var debounceMs: Int64
    private let maxPulseDurationMs: Int64
    private var peakThreshold: Float
    private var releaseThreshold: Float
    private let ambientCeiling: Float = 1.15

    private var ambientEma: Float = 0
    private var gyroEma: Float = 0
    private var prevMag: Float = 0
    private var hasPrevSample = false
    private var inPulse = false
    private var waitingForCalm = false
    private var pulseStartMs: Int64 = 0
    private var pulseAmbientBaseline: Float = 0
    private var pulsePeakMag: Float = 0
    private var pulseMaxRise: Float = 0
    private var lastAcceptedTapMs: Int64?
    private var blankUntilMs: Int64?
    private var gyroVetoUntilMs: Int64?
    private var pendingSuppressMs: Int64 = 0

    init(sensitivityLevel: Int = TapSensitivity.medium, debounceMs: Int64 = 350, maxPulseDurationMs: Int64 = 135) {
        self.debounceMs = debounceMs
        self.maxPulseDurationMs = maxPulseDurationMs
        self.peakThreshold = Self.threshold(for: sensitivityLevel)
        self.releaseThreshold = peakThreshold * 0.55
    }

    mutating func setSensitivity(_ level: Int) {
        peakThreshold = Self.threshold(for: level)
        releaseThreshold = peakThreshold * 0.55
    }

    mutating func setMinDebounceMs(_ ms: Int64) {
        debounceMs = Swift.max(ms, 120)
    }

    /// Ignore the sensor for `durationMs` (screen touch shock, haptic motor rebound).
    mutating func suppress(forMs durationMs: Int64) {
        if durationMs > pendingSuppressMs { pendingSuppressMs = durationMs }
    }

    mutating func reset() {
        ambientEma = 0; gyroEma = 0; prevMag = 0; hasPrevSample = false
        inPulse = false; waitingForCalm = false
        pulseStartMs = 0; pulseAmbientBaseline = 0; pulsePeakMag = 0; pulseMaxRise = 0
        lastAcceptedTapMs = nil; blankUntilMs = nil; gyroVetoUntilMs = nil
        pendingSuppressMs = 0
    }

    /// Feeds angular velocity (rad/s). Finger taps stay below ~0.8 rad/s, wrist gestures exceed 1.6 rad/s.
    mutating func onGyroSample(gx: Float, gy: Float, gz: Float, timestampMs: Int64) {
        let gyroMag = (gx * gx + gy * gy + gz * gz).squareRoot()
        gyroEma = 0.85 * gyroEma + 0.15 * gyroMag

        if gyroMag >= Self.gyroVetoRadS || gyroEma >= Self.gyroAmbientCeilingRadS {
            let candidate = timestampMs + Self.gyroVetoCooldownMs
            if gyroVetoUntilMs == nil || candidate > gyroVetoUntilMs! {
                gyroVetoUntilMs = candidate
            }
            inPulse = false
        }
    }

    /// Returns `true` when a finger tap is detected on this sample.
    mutating func onSample(ax: Float, ay: Float, az: Float, timestampMs: Int64) -> Bool {
        if pendingSuppressMs > 0 {
            let candidate = timestampMs + pendingSuppressMs
            pendingSuppressMs = 0
            if blankUntilMs == nil || candidate > blankUntilMs! { blankUntilMs = candidate }
            inPulse = false
            waitingForCalm = false
        }

        let mag = (ax * ax + ay * ay + az * az).squareRoot()
        let rise = hasPrevSample ? Swift.max(mag - prevMag, 0) : mag
        prevMag = mag
        hasPrevSample = true

        let prevAmbient = ambientEma
        ambientEma = 0.90 * ambientEma + 0.10 * mag

        if let blank = blankUntilMs, timestampMs < blank {
            inPulse = false
            return false
        }
        if let veto = gyroVetoUntilMs, timestampMs < veto {
            inPulse = false
            return false
        }

        if waitingForCalm {
            if mag <= releaseThreshold { waitingForCalm = false }
            return false
        }

        var detected = false
        if !inPulse {
            if mag >= peakThreshold {
                inPulse = true
                pulseStartMs = timestampMs
                pulseAmbientBaseline = prevAmbient
                pulsePeakMag = mag
                pulseMaxRise = rise
            }
        } else {
            if mag > pulsePeakMag { pulsePeakMag = mag }
            if rise > pulseMaxRise { pulseMaxRise = rise }

            let duration = timestampMs - pulseStartMs
            if duration > maxPulseDurationMs {
                // Sustained motion rather than a crisp tap: wait until it settles before re-arming.
                inPulse = false
                waitingForCalm = true
            } else if mag <= releaseThreshold {
                inPulse = false
                let notWalking = pulseAmbientBaseline <= ambientCeiling
                let crispTransient = pulseMaxRise >= peakThreshold * Self.minRiseRatio
                let withinTapCeiling = pulsePeakMag <= Self.maxFingerTapAccel
                let debounced = lastAcceptedTapMs.map { timestampMs - $0 >= debounceMs } ?? true
                if notWalking && crispTransient && withinTapCeiling && debounced {
                    lastAcceptedTapMs = timestampMs
                    detected = true
                }
            }
        }
        return detected
    }

    /// Piecewise-linear interpolation: 1→1.15, 25→0.95, 60→0.55, 90→0.32, 100→0.22 (m/s²).
    static func threshold(for sensitivityLevel: Int) -> Float {
        let s = TapSensitivity.clamp(sensitivityLevel)
        func lerp(_ from: Int, _ to: Int, _ a: Float, _ b: Float) -> Float {
            let t = Float(s - from) / Float(to - from)
            return a + (b - a) * t
        }
        switch s {
        case ...TapSensitivity.low: return lerp(TapSensitivity.min, TapSensitivity.low, 1.15, 0.95)
        case ...TapSensitivity.medium: return lerp(TapSensitivity.low, TapSensitivity.medium, 0.95, 0.55)
        case ...TapSensitivity.high: return lerp(TapSensitivity.medium, TapSensitivity.high, 0.55, 0.32)
        default: return lerp(TapSensitivity.high, TapSensitivity.max, 0.32, 0.22)
        }
    }
}

/// Counts consecutive taps within `maxGapMs` to detect double-tap / triple-tap gestures.
struct MultiTapGestureTracker {
    private let maxGapMs: Int64
    private var tapCount = 0
    private var lastTapMs: Int64?

    init(maxGapMs: Int64 = 750) {
        self.maxGapMs = maxGapMs
    }

    mutating func registerTap(nowMs: Int64, requiredTaps: Int) -> Bool {
        if requiredTaps <= 1 {
            reset()
            return true
        }
        if let last = lastTapMs, nowMs - last <= maxGapMs {
            tapCount += 1
        } else {
            tapCount = 1
        }
        lastTapMs = nowMs
        if tapCount >= requiredTaps {
            reset()
            return true
        }
        return false
    }

    mutating func reset() {
        tapCount = 0
        lastTapMs = nil
    }
}
