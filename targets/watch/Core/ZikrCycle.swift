import Foundation

/// Foreground Zikr session state. Mirrors `ActiveZikrState` from the Android watch app.
struct ActiveZikrState: Equatable {
    var sessionActive = false
    var sensorEnabled = true
    var steps: [ZikrItem] = defaultZikrItems
    var currentStepIndex = 0
    var count = 0
    var totalCount = 0
    var isCompleted = false
    var touchTaps = 0
    var sensorTaps = 0
    var startedAt: Int64 = 0
    var sensitivity: Int = TapSensitivity.medium
    var lastSensorPulseAt: Int64 = 0
    var testModeActive = false
    var testTapCount = 0
    var lastTestTapAt: Int64 = 0

    var currentStep: ZikrItem {
        steps.indices.contains(currentStepIndex) ? steps[currentStepIndex] : defaultZikrItems[0]
    }
    var zikrId: String { currentStep.id }
    var zikrLabel: String { currentStep.label }
    var zikrArabic: String { currentStep.arabic }
    var target: Int { currentStep.defaultTarget }
    var completedCycles: Int { isCompleted ? steps.count : currentStepIndex }

    /// Records one tap. Returns the new state and whether the tap finished the current step.
    func withRecordedTap(fromSensor: Bool, nowMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> (ActiveZikrState, Bool) {
        if isCompleted { return (self, false) }

        let stepTarget = target
        let rawNext = count + 1
        let stepFinished = stepTarget > 0 && rawNext >= stepTarget
        let nextTotal = totalCount + 1

        var next = self
        next.startedAt = startedAt > 0 ? startedAt : nowMs
        next.touchTaps = touchTaps + (fromSensor ? 0 : 1)
        next.sensorTaps = sensorTaps + (fromSensor ? 1 : 0)
        next.lastSensorPulseAt = fromSensor ? nowMs : lastSensorPulseAt
        next.totalCount = nextTotal

        if !stepFinished {
            next.count = rawNext
            return (next, false)
        }

        let hasNextStep = currentStepIndex + 1 < steps.count
        next.currentStepIndex = hasNextStep ? currentStepIndex + 1 : currentStepIndex
        next.count = 0
        next.isCompleted = !hasNextStep
        next.sessionActive = hasNextStep ? sessionActive : false
        return (next, true)
    }

    func resettingKeepingSteps(nowMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> ActiveZikrState {
        var next = self
        next.currentStepIndex = 0
        next.count = 0
        next.totalCount = 0
        next.isCompleted = false
        next.touchTaps = 0
        next.sensorTaps = 0
        next.startedAt = sessionActive ? nowMs : 0
        return next
    }
}
