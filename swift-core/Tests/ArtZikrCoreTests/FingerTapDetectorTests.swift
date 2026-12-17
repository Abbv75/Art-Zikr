import XCTest
@testable import ArtZikrCore

final class FingerTapDetectorTests: XCTestCase {

    func testDetectsCrispFingerTapImpulse() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.medium)
        var detections = 0
        for t in stride(from: Int64(0), through: 100, by: 10) {
            if p.onSample(ax: 0.08, ay: 0.05, az: 0.0, timestampMs: t) { detections += 1 }
        }
        if p.onSample(ax: 0.65, ay: 0.2, az: 0.1, timestampMs: 110) { detections += 1 }
        if p.onSample(ax: 0.58, ay: 0.1, az: 0.1, timestampMs: 120) { detections += 1 }
        if p.onSample(ax: 0.15, ay: 0.05, az: 0.0, timestampMs: 130) { detections += 1 }
        XCTAssertEqual(detections, 1)
    }

    func testDetectsVeryLightTapOnHighSensitivityAndIgnoresRestJitter() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.high)
        var detections = 0
        for t in stride(from: Int64(0), through: 100, by: 10) {
            if p.onSample(ax: 0.12, ay: 0.08, az: 0.05, timestampMs: t) { detections += 1 }
        }
        XCTAssertEqual(detections, 0)
        if p.onSample(ax: 0.38, ay: 0.1, az: 0.05, timestampMs: 120) { detections += 1 }
        if p.onSample(ax: 0.10, ay: 0.05, az: 0.0, timestampMs: 140) { detections += 1 }
        XCTAssertEqual(detections, 1)
    }

    func testDebouncesRapidDoubleBounceWithinWindow() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.medium, debounceMs: 350)
        var detections = 0
        if p.onSample(ax: 3.5, ay: 0, az: 0, timestampMs: 100) { detections += 1 }
        if p.onSample(ax: 0.2, ay: 0, az: 0, timestampMs: 140) { detections += 1 }
        if p.onSample(ax: 3.5, ay: 0, az: 0, timestampMs: 200) { detections += 1 }
        if p.onSample(ax: 0.2, ay: 0, az: 0, timestampMs: 240) { detections += 1 }
        if p.onSample(ax: 3.5, ay: 0, az: 0, timestampMs: 520) { detections += 1 }
        if p.onSample(ax: 0.2, ay: 0, az: 0, timestampMs: 560) { detections += 1 }
        XCTAssertEqual(detections, 2)
    }

    func testSuppressesHapticOrTouchReboundDuringBlankingWindow() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.high)
        var detections = 0
        p.suppress(forMs: 550)
        for t in [Int64(100), 220, 400] {
            if p.onSample(ax: 2.5, ay: 1.5, az: 1.0, timestampMs: t) { detections += 1 }
            if p.onSample(ax: 0.05, ay: 0.05, az: 0.05, timestampMs: t + 20) { detections += 1 }
        }
        XCTAssertEqual(detections, 0)
        if p.onSample(ax: 0.8, ay: 0.1, az: 0.05, timestampMs: 700) { detections += 1 }
        if p.onSample(ax: 0.05, ay: 0.05, az: 0.05, timestampMs: 720) { detections += 1 }
        XCTAssertEqual(detections, 1)
    }

    func testRejectsSustainedWalkingOrArmSwing() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.medium)
        var detections = 0
        for t in stride(from: Int64(0), through: 2000, by: 20) {
            let swing = Float(4.0 * sin(Double(t) / 140.0))
            if p.onSample(ax: swing, ay: 0.5, az: 0.2, timestampMs: t) { detections += 1 }
        }
        XCTAssertEqual(detections, 0)
    }

    func testContinuousSensitivityInterpolatesMonotonically() {
        let firm = FingerTapSignalProcessor.threshold(for: 1)
        let low = FingerTapSignalProcessor.threshold(for: 25)
        let medium = FingerTapSignalProcessor.threshold(for: 60)
        let high = FingerTapSignalProcessor.threshold(for: 90)
        let ultra = FingerTapSignalProcessor.threshold(for: 100)
        XCTAssertTrue(firm > low && low > medium && medium > high && high > ultra)
        XCTAssertEqual(low, 0.95, accuracy: 0.001)
        XCTAssertEqual(medium, 0.55, accuracy: 0.001)
        XCTAssertEqual(high, 0.32, accuracy: 0.001)
        XCTAssertEqual(ultra, 0.22, accuracy: 0.001)
    }

    func testDetectsDoubleAndTripleTapGesturesAndResetsOnTimeout() {
        var tracker = MultiTapGestureTracker(maxGapMs: 700)
        XCTAssertFalse(tracker.registerTap(nowMs: 1000, requiredTaps: 2))
        XCTAssertTrue(tracker.registerTap(nowMs: 1400, requiredTaps: 2))

        XCTAssertFalse(tracker.registerTap(nowMs: 2000, requiredTaps: 2))
        XCTAssertFalse(tracker.registerTap(nowMs: 2900, requiredTaps: 2))
        XCTAssertTrue(tracker.registerTap(nowMs: 3200, requiredTaps: 2))

        XCTAssertFalse(tracker.registerTap(nowMs: 5000, requiredTaps: 3))
        XCTAssertFalse(tracker.registerTap(nowMs: 5300, requiredTaps: 3))
        XCTAssertTrue(tracker.registerTap(nowMs: 5650, requiredTaps: 3))
    }

    func testRejectsWristRotationAndPostTurnDecelerationSpike() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.high)
        var detections = 0

        p.onGyroSample(gx: 2.6, gy: 0.9, gz: 0.3, timestampMs: 100)
        if p.onSample(ax: 1.1, ay: 0.4, az: 0.2, timestampMs: 110) { detections += 1 }
        if p.onSample(ax: 0.1, ay: 0.05, az: 0.0, timestampMs: 130) { detections += 1 }

        p.onGyroSample(gx: 0.2, gy: 0.1, gz: 0.05, timestampMs: 250)
        if p.onSample(ax: 0.9, ay: 0.2, az: 0.1, timestampMs: 260) { detections += 1 }
        if p.onSample(ax: 0.08, ay: 0.04, az: 0.0, timestampMs: 280) { detections += 1 }
        XCTAssertEqual(detections, 0)

        p.onGyroSample(gx: 0.30, gy: 0.15, gz: 0.05, timestampMs: 650)
        if p.onSample(ax: 0.05, ay: 0.05, az: 0.0, timestampMs: 660) { detections += 1 }
        if p.onSample(ax: 0.55, ay: 0.12, az: 0.05, timestampMs: 670) { detections += 1 }
        if p.onSample(ax: 0.06, ay: 0.04, az: 0.0, timestampMs: 690) { detections += 1 }
        XCTAssertEqual(detections, 1)
    }

    func testRejectsSlowGradualArmLiftAndViolentShake() {
        var p = FingerTapSignalProcessor(sensitivityLevel: TapSensitivity.medium)
        var detections = 0
        let ramp: [Float] = [0.10, 0.24, 0.38, 0.50, 0.62, 0.48, 0.34, 0.15]
        for (i, v) in ramp.enumerated() {
            if p.onSample(ax: v, ay: 0, az: 0, timestampMs: 100 + Int64(i) * 10) { detections += 1 }
        }
        XCTAssertEqual(detections, 0)

        if p.onSample(ax: 0.05, ay: 0, az: 0, timestampMs: 800) { detections += 1 }
        if p.onSample(ax: 12.0, ay: 1.0, az: 0.5, timestampMs: 810) { detections += 1 }
        if p.onSample(ax: 0.08, ay: 0, az: 0, timestampMs: 830) { detections += 1 }
        XCTAssertEqual(detections, 0)
    }
}
