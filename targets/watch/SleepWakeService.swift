import Foundation
import WatchKit

struct WakeAlarmState: Equatable {
    var armed = false
    var armedPrayerName: String?
    var armedTargetMs: Int64?
    var ringing = false
    var ringingPrayerName: String?
}

/// Manages the watchOS smart-alarm wake-up check.
/// Because watchOS requires smart alarms to be armed from the foreground (up to 36h ahead),
/// the user arms it from the Watch screen; when triggered, `SleepMotionClassifier` checks motion
/// and rings via haptic loop + time-sensitive notification if still sleeping.
@MainActor
final class SleepWakeService: ObservableObject {
    @Published private(set) var state = WakeAlarmState()

    private let runtime: ExtendedRuntimeController
    private var sensorCheck: MotionSensorController?

    init(runtime: ExtendedRuntimeController) {
        self.runtime = runtime
        if let saved = WatchStorage.loadArmedWake(), saved.targetMs > PrayerScheduleHelper.nowMs() {
            state.armed = true
            state.armedPrayerName = saved.prayerName
            state.armedTargetMs = saved.targetMs
        }
    }

    /// Finds the next eligible prayer in `sleepWakePrayers` within the next 36 hours and arms the smart alarm.
    func armNextWake(payload: PrayerSchedulePayload?) {
        guard let payload, payload.sleepWakeEnabled, !payload.sleepWakePrayers.isEmpty else { return }
        let nowMs = PrayerScheduleHelper.nowMs()
        let maxHorizonMs: Int64 = 36 * 3600 * 1000
        let delayMs = Int64(Swift.max(1, payload.sleepWakeDelayMinutes)) * 60_000

        for day in payload.days {
            for entry in day.alertableEntries() where payload.sleepWakePrayers.contains(entry.name) {
                let targetMs = entry.epochMs + delayMs
                let delta = targetMs - nowMs
                if delta > 5_000 && delta <= maxHorizonMs {
                    let targetDate = Date(timeIntervalSince1970: Double(targetMs) / 1000.0)
                    WatchStorage.saveArmedWake(targetMs: targetMs, prayerName: entry.name)
                    state.armed = true
                    state.armedPrayerName = entry.name
                    state.armedTargetMs = targetMs
                    runtime.scheduleSmartAlarm(at: targetDate) { [weak self] in
                        Task { @MainActor in
                            self?.evaluateAndRingIfSleeping(prayerName: entry.name, prayerEpochMs: entry.epochMs)
                        }
                    }
                    WKInterfaceDevice.current().play(.success)
                    return
                }
            }
        }
    }

    func disarm() {
        runtime.cancelSmartAlarm()
        WatchStorage.saveArmedWake(targetMs: nil, prayerName: nil)
        state.armed = false
        state.armedPrayerName = nil
        state.armedTargetMs = nil
    }

    func dismissRinging() {
        WatchStorage.markUserAwake()
        sensorCheck?.stop()
        sensorCheck = nil
        state.ringing = false
        state.ringingPrayerName = nil
        disarm()
    }

    private func evaluateAndRingIfSleeping(prayerName: String, prayerEpochMs: Int64) {
        let markedAwake = WatchStorage.lastAwakeMs() >= prayerEpochMs
        if markedAwake {
            disarm()
            return
        }

        // Sample 3 seconds of CoreMotion to confirm whether the user is moving or still asleep.
        let probe = MotionSensorController(initialSensitivityLevel: TapSensitivity.medium) {}
        probe.start()
        self.sensorCheck = probe

        DispatchQueue.main.asyncAfter(deadline: .now() + 3.0) { [weak self] in
            guard let self else { return }
            probe.stop()
            self.sensorCheck = nil

            let samples = probe.recentAccelSamples
            let meanAccel: Float = samples.isEmpty ? 0 : samples.reduce(0, +) / Float(samples.count)
            let activeCount = samples.filter { $0 > 1.2 }.count
            let activeRatio: Float = samples.isEmpty ? 0 : Float(activeCount) / Float(samples.count)

            let eval = SleepMotionClassifier.evaluate(
                markedAwakeAfterPrayer: WatchStorage.lastAwakeMs() >= prayerEpochMs,
                stepsDeltaSincePrayer: nil,
                activeAccelRatio: activeRatio,
                meanLinearAccel: meanAccel
            )

            if eval == .sleeping {
                self.state.ringing = true
                self.state.ringingPrayerName = prayerName
                self.runtime.playAlarmHaptic { [weak self] in
                    self?.state.ringing ?? false
                }
            } else {
                self.disarm()
            }
        }
    }
}
