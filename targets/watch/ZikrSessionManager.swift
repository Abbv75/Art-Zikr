import Foundation
import WatchKit

enum WatchForegroundMode: Equatable {
    case hidden
    case prayers
    case zikrCounter
    case zikrSettings
}

/// Foreground-only Zikr & multi-tap gesture coordinator for watchOS.
/// Mirrors Android `ZikrSessionManager`:
/// - `prayers`: double tap opens Zikr
/// - `zikrCounter` (idle): triple tap starts session; active: single tap increments
/// - `zikrCounter` (completed): double tap validates & returns to Home
/// - `zikrSettings`: live tap test without modifying real count
/// Starts a Mindfulness `WKExtendedRuntimeSession` while counting so the app stays active ~10 min.
@MainActor
final class ZikrSessionManager: ObservableObject {
    @Published private(set) var state: ActiveZikrState

    private let connectivity: WatchConnectivityManager
    private let runtime: ExtendedRuntimeController
    private var sensorController: MotionSensorController?
    private var gestureTracker = MultiTapGestureTracker(maxGapMs: 750)
    private var currentMode: WatchForegroundMode = .hidden
    private var lastTouchTapMs: Int64 = 0

    var onNavigateToZikr: (() -> Void)?
    var onNavigateToPrayers: (() -> Void)?

    init(connectivity: WatchConnectivityManager, runtime: ExtendedRuntimeController) {
        self.connectivity = connectivity
        self.runtime = runtime
        let cfg = WatchStorage.loadZikrConfig()
        var initial = ActiveZikrState()
        initial.steps = cfg.items
        initial.sensitivity = cfg.tapSensitivity
        self.state = initial

        self.sensorController = MotionSensorController(initialSensitivityLevel: cfg.tapSensitivity) { [weak self] in
            Task { @MainActor in
                self?.handleSensorTap()
            }
        }
    }

    func setForegroundMode(_ mode: WatchForegroundMode) {
        let modeChanged = currentMode != mode
        currentMode = mode
        if modeChanged { gestureTracker.reset() }

        if mode == .hidden {
            sensorController?.stop()
            runtime.stopMindfulnessSession()
            if state.sessionActive || state.testModeActive {
                state.sessionActive = false
                state.testModeActive = false
                state.testTapCount = 0
            }
            return
        }

        let isSettingsTest = (mode == .zikrSettings) && !state.isCompleted
        state.testModeActive = isSettingsTest
        if !isSettingsTest { state.testTapCount = 0 }

        if modeChanged && mode == .zikrCounter {
            sensorController?.suppress(forMs: 550)
        }
        syncSensorAndRuntime()
    }

    func reloadConfig() {
        let cfg = WatchStorage.loadZikrConfig()
        sensorController?.setSensitivity(cfg.tapSensitivity)
        state.sensitivity = cfg.tapSensitivity
        state.steps = cfg.items
        if !state.sessionActive && state.totalCount == 0 {
            state.currentStepIndex = 0
            state.count = 0
            state.isCompleted = false
        } else if !cfg.items.isEmpty {
            state.currentStepIndex = Swift.min(state.currentStepIndex, cfg.items.count - 1)
        }
    }

    func startSession() {
        guard currentMode != .hidden else { return }
        if state.isCompleted {
            state = state.resettingKeepingSteps()
        }
        if !state.sessionActive {
            state.sessionActive = true
            if state.startedAt == 0 { state.startedAt = PrayerScheduleHelper.nowMs() }
        }
        gestureTracker.reset()
        syncSensorAndRuntime()
    }

    func recordTouchTap() {
        guard currentMode == .zikrCounter else { return }
        let now = PrayerScheduleHelper.nowMs()
        if now - lastTouchTapMs >= 160 {
            lastTouchTapMs = now
            incrementCount(fromSensor: false)
        }
    }

    func toggleSensor() {
        state.sensorEnabled.toggle()
        syncSensorAndRuntime()
    }

    func setSensitivity(_ level: Int) {
        let clamped = TapSensitivity.clamp(level)
        WatchStorage.saveSensitivityOverride(clamped)
        sensorController?.setSensitivity(clamped)
        state.sensitivity = clamped
    }

    func selectZikr(_ id: String) {
        if let idx = state.steps.firstIndex(where: { $0.id == id }) {
            state.currentStepIndex = idx
            state.count = 0
            state.isCompleted = false
        }
    }

    func reset() {
        state = state.resettingKeepingSteps()
        syncSensorAndRuntime()
    }

    func resetTestCounter() {
        state.testTapCount = 0
        state.lastTestTapAt = 0
    }

    #if targetEnvironment(simulator)
    func simulateSensorTap(count: Int = 1) {
        guard state.sensorEnabled else { return }
        for _ in 0..<max(1, count) {
            handleSensorTap()
        }
    }
    #endif

    func stopAndSave() {
        finishSession(keepCompletedScreen: false)
    }

    func dismissCompleted() {
        gestureTracker.reset()
        state.sessionActive = false
        state.currentStepIndex = 0
        state.count = 0
        state.totalCount = 0
        state.isCompleted = false
        state.touchTaps = 0
        state.sensorTaps = 0
        state.startedAt = 0
        syncSensorAndRuntime()
    }

    private func syncSensorAndRuntime() {
        if state.sessionActive && !state.isCompleted && currentMode == .zikrCounter {
            runtime.startMindfulnessSession()
        } else {
            runtime.stopMindfulnessSession()
        }

        guard currentMode != .hidden, state.sensorEnabled else {
            sensorController?.stop()
            return
        }
        let singleTap = (currentMode == .zikrCounter && state.sessionActive && !state.isCompleted)
            || (currentMode == .zikrSettings && !state.isCompleted)
        sensorController?.setMinDebounceMs(singleTap ? 350 : 200)
        sensorController?.start()
    }

    private func handleSensorTap() {
        guard currentMode != .hidden else { return }
        let now = PrayerScheduleHelper.nowMs()

        switch currentMode {
        case .hidden:
            break
        case .prayers:
            if gestureTracker.registerTap(nowMs: now, requiredTaps: 2) {
                WKInterfaceDevice.current().play(.click)
                sensorController?.suppress(forMs: 600)
                onNavigateToZikr?()
            }
        case .zikrSettings:
            if state.isCompleted {
                if gestureTracker.registerTap(nowMs: now, requiredTaps: 2) {
                    WKInterfaceDevice.current().play(.click)
                    sensorController?.suppress(forMs: 600)
                    dismissCompleted()
                    onNavigateToPrayers?()
                }
            } else {
                incrementCount(fromSensor: true)
            }
        case .zikrCounter:
            if state.isCompleted {
                if gestureTracker.registerTap(nowMs: now, requiredTaps: 2) {
                    WKInterfaceDevice.current().play(.click)
                    sensorController?.suppress(forMs: 600)
                    dismissCompleted()
                    onNavigateToPrayers?()
                }
            } else if !state.sessionActive {
                if gestureTracker.registerTap(nowMs: now, requiredTaps: 3) {
                    WKInterfaceDevice.current().play(.start)
                    sensorController?.suppress(forMs: 650)
                    startSession()
                }
            } else {
                incrementCount(fromSensor: true)
            }
        }
    }

    private func incrementCount(fromSensor: BooleanLike) {
        guard currentMode != .hidden else { return }
        if state.testModeActive {
            guard fromSensor else { return }
            state.testTapCount += 1
            state.lastTestTapAt = PrayerScheduleHelper.nowMs()
            sensorController?.suppress(forMs: 380)
            WKInterfaceDevice.current().play(.click)
            return
        }

        if state.isCompleted { return }
        WatchStorage.markUserAwake()

        let (next, stepFinished) = state.withRecordedTap(fromSensor: fromSensor)
        state = next

        let suppressMs: Int64 = (next.isCompleted || stepFinished) ? 750 : (fromSensor ? 380 : 550)
        sensorController?.suppress(forMs: suppressMs)

        if next.isCompleted {
            gestureTracker.reset()
            WKInterfaceDevice.current().play(.success)
            finishSession(keepCompletedScreen: true)
            syncSensorAndRuntime()
            return
        }

        WKInterfaceDevice.current().play(stepFinished ? .directionUp : .click)
    }

    private func finishSession(keepCompletedScreen: Bool) {
        sensorController?.stop()
        if state.totalCount > 0 {
            let source = (state.sensorTaps > 0 && state.touchTaps > 0)
                ? "mixed"
                : (state.sensorTaps > 0 ? "sensor" : "touch")
            let label = state.steps.count > 1
                ? "Cycle Zikiri (" + state.steps.map { String($0.defaultTarget) }.joined(separator: "/") + ")"
                : state.zikrLabel
            let record = ZikrSessionRecord(
                id: UUID().uuidString,
                zikrId: state.zikrId,
                zikrLabel: label,
                count: state.totalCount,
                target: state.steps.reduce(0) { $0 + $1.defaultTarget },
                source: source,
                startedAt: state.startedAt > 0 ? state.startedAt : PrayerScheduleHelper.nowMs(),
                endedAt: PrayerScheduleHelper.nowMs()
            )
            connectivity.sendZikrSession(record)
        }

        if keepCompletedScreen {
            state.sessionActive = false
        } else {
            dismissCompleted()
        }
    }
}

private typealias BooleanLike = Bool
