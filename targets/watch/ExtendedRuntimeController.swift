import Foundation
import WatchKit

/// Manages `WKExtendedRuntimeSession` for:
/// 1. Mindfulness ("self-care") during Zikiri — keeps app active ~10 min even when wrist drops.
/// 2. Smart alarm ("smart-alarm") when armed before sleep — wakes app for sleep check & haptics.
final class ExtendedRuntimeController: NSObject, ObservableObject, WKExtendedRuntimeSessionDelegate {
    @Published private(set) var zikrSessionRunning = false
    @Published private(set) var smartAlarmSessionRunning = false

    private var zikrSession: WKExtendedRuntimeSession?
    private var alarmSession: WKExtendedRuntimeSession?
    private var onSmartAlarmTriggered: (() -> Void)?

    func startMindfulnessSession() {
        #if targetEnvironment(simulator)
        DispatchQueue.main.async { self.zikrSessionRunning = true }
        return
        #else
        if zikrSession?.state == .running { return }
        let s = WKExtendedRuntimeSession()
        s.delegate = self
        zikrSession = s
        s.start()
        #endif
    }

    func stopMindfulnessSession() {
        #if targetEnvironment(simulator)
        DispatchQueue.main.async { self.zikrSessionRunning = false }
        return
        #else
        zikrSession?.invalidate()
        zikrSession = nil
        DispatchQueue.main.async { self.zikrSessionRunning = false }
        #endif
    }

    func scheduleSmartAlarm(at date: Date, onTrigger: @escaping () -> Void) {
        onSmartAlarmTriggered = onTrigger
        alarmSession?.invalidate()
        #if targetEnvironment(simulator)
        DispatchQueue.main.async { self.smartAlarmSessionRunning = true }
        return
        #else
        let s = WKExtendedRuntimeSession()
        s.delegate = self
        alarmSession = s
        s.start(at: date)
        DispatchQueue.main.async { self.smartAlarmSessionRunning = true }
        #endif
    }

    func cancelSmartAlarm() {
        alarmSession?.invalidate()
        alarmSession = nil
        DispatchQueue.main.async { self.smartAlarmSessionRunning = false }
    }

    /// Plays continuous haptic alert during an active smart alarm session.
    func playAlarmHaptic(completion: @escaping () -> Bool) {
        alarmSession?.notifyUser(hapticType: .notification) { _ in
            completion() ? 2.5 : 0
        }
    }

    // MARK: - WKExtendedRuntimeSessionDelegate

    func extendedRuntimeSessionDidStart(_ extendedRuntimeSession: WKExtendedRuntimeSession) {
        DispatchQueue.main.async {
            if extendedRuntimeSession === self.zikrSession {
                self.zikrSessionRunning = true
            } else if extendedRuntimeSession === self.alarmSession {
                self.smartAlarmSessionRunning = true
                self.onSmartAlarmTriggered?()
            }
        }
    }

    func extendedRuntimeSessionWillExpire(_ extendedRuntimeSession: WKExtendedRuntimeSession) {
        DispatchQueue.main.async {
            if extendedRuntimeSession === self.zikrSession {
                self.zikrSessionRunning = false
            }
        }
    }

    func extendedRuntimeSession(
        _ extendedRuntimeSession: WKExtendedRuntimeSession,
        didInvalidateWith reason: WKExtendedRuntimeSessionInvalidationReason,
        error: Error?
    ) {
        DispatchQueue.main.async {
            if extendedRuntimeSession === self.zikrSession {
                self.zikrSessionRunning = false
                self.zikrSession = nil
            } else if extendedRuntimeSession === self.alarmSession {
                self.smartAlarmSessionRunning = false
                self.alarmSession = nil
            }
        }
    }
}
