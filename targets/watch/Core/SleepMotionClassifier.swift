import Foundation

enum SleepEvaluation: Equatable {
    case awake
    case sleeping
}

/// Safety-first policy for the post-prayer wake-up check: only suppress the alarm when clear wakefulness
/// evidence is observed (user confirmation, walking steps, or sustained wrist motion).
enum SleepMotionClassifier {
    static func evaluate(
        markedAwakeAfterPrayer: Bool,
        stepsDeltaSincePrayer: Int?,
        activeAccelRatio: Float,
        meanLinearAccel: Float
    ) -> SleepEvaluation {
        if markedAwakeAfterPrayer { return .awake }
        if let steps = stepsDeltaSincePrayer, steps >= 12 { return .awake }
        if activeAccelRatio >= 0.20 || meanLinearAccel >= 0.85 { return .awake }
        return .sleeping
    }
}
