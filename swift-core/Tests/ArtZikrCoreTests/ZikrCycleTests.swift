import XCTest
@testable import ArtZikrCore

final class ZikrCycleTests: XCTestCase {

    func testCompletesDefault333333CycleAndTriggersFinalCompletionScreen() {
        var state = ActiveZikrState()
        state.sessionActive = true
        XCTAssertEqual(state.steps.count, 3)
        XCTAssertEqual(state.zikrLabel, "SubhanAllah")

        for i in 0..<33 { state = state.withRecordedTap(fromSensor: true, nowMs: 1000 + Int64(i)).0 }
        XCTAssertFalse(state.isCompleted)
        XCTAssertEqual(state.count, 0)
        XCTAssertEqual(state.completedCycles, 1)
        XCTAssertEqual(state.totalCount, 33)
        XCTAssertEqual(state.zikrLabel, "Alhamdulillah")

        for i in 0..<33 { state = state.withRecordedTap(fromSensor: false, nowMs: 2000 + Int64(i)).0 }
        XCTAssertFalse(state.isCompleted)
        XCTAssertEqual(state.completedCycles, 2)
        XCTAssertEqual(state.totalCount, 66)
        XCTAssertEqual(state.zikrLabel, "Allahu Akbar")

        for i in 0..<32 { state = state.withRecordedTap(fromSensor: true, nowMs: 3000 + Int64(i)).0 }
        XCTAssertFalse(state.isCompleted)
        XCTAssertEqual(state.count, 32)
        XCTAssertEqual(state.totalCount, 98)

        let (finished, stepCompleted) = state.withRecordedTap(fromSensor: true, nowMs: 4000)
        XCTAssertTrue(stepCompleted)
        XCTAssertTrue(finished.isCompleted)
        XCTAssertFalse(finished.sessionActive)
        XCTAssertEqual(finished.completedCycles, 3)
        XCTAssertEqual(finished.totalCount, 99)
    }

    func testSupportsCustomStepTargetsConfiguredFromMobile() {
        let custom = [
            ZikrItem(id: "subhanallah", label: "SubhanAllah", arabic: "سبحان الله", defaultTarget: 10),
            ZikrItem(id: "istighfar", label: "Astaghfirullah", arabic: "أستغفر الله", defaultTarget: 20),
        ]
        var state = ActiveZikrState()
        state.steps = custom
        state.sessionActive = true

        for _ in 0..<10 { state = state.withRecordedTap(fromSensor: false).0 }
        XCTAssertFalse(state.isCompleted)
        XCTAssertEqual(state.zikrLabel, "Astaghfirullah")
        XCTAssertEqual(state.completedCycles, 1)
        XCTAssertEqual(state.totalCount, 10)

        for _ in 0..<20 { state = state.withRecordedTap(fromSensor: false).0 }
        XCTAssertTrue(state.isCompleted)
        XCTAssertEqual(state.completedCycles, 2)
        XCTAssertEqual(state.totalCount, 30)
    }

    func testResetKeepsStepsAndClearsProgress() {
        var state = ActiveZikrState()
        state.sessionActive = true
        for _ in 0..<5 { state = state.withRecordedTap(fromSensor: false).0 }
        let reset = state.resettingKeepingSteps(nowMs: 777)
        XCTAssertEqual(reset.count, 0)
        XCTAssertEqual(reset.totalCount, 0)
        XCTAssertEqual(reset.steps.count, 3)
        XCTAssertEqual(reset.startedAt, 777)
    }
}
