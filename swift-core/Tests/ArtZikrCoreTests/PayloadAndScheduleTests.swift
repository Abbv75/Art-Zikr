import XCTest
@testable import ArtZikrCore

final class PayloadAndScheduleTests: XCTestCase {

    private func day(_ date: String, base: Int64) -> PrayerDaySchedule {
        PrayerDaySchedule(
            date: date, fajr: base, sunrise: base + 1000, dhuhr: base + 2000,
            asr: base + 3000, maghrib: base + 4000, isha: base + 5000,
            times: ["Fajr": "05:55", "Sunrise": "06:45", "Dhuhr": "12:26", "Asr": "15:43", "Maghrib": "18:08", "Isha": "18:58"]
        )
    }

    func testFindsNextPrayerAcrossDaysAndFormatsRemaining() {
        let days = [day("2026-12-14", base: 10_000), day("2026-12-15", base: 100_000)]
        // Day 1 entries: Fajr 10000, Shuruq 11000, Dhuhr 12000, Asr 13000, Maghrib 14000, Isha 15000.
        let next = PrayerScheduleHelper.findNextPrayer(days: days, nowMs: 12_500)
        XCTAssertEqual(next?.entry.name, "Asr")
        XCTAssertEqual(next?.remainingMs, 500)

        let rolled = PrayerScheduleHelper.findNextPrayer(days: days, nowMs: 16_000)
        XCTAssertEqual(rolled?.entry.name, "Fajr")
        XCTAssertEqual(rolled?.date, "2026-12-15")

        XCTAssertNil(PrayerScheduleHelper.findNextPrayer(days: days, nowMs: 999_999))
    }

    func testExcludesSunriseForAlertableEntries() {
        let days = [day("2026-12-14", base: 10_000)]
        let next = PrayerScheduleHelper.findNextPrayer(days: days, nowMs: 10_100, includeSunrise: false)
        XCTAssertEqual(next?.entry.name, "Dhuhr")
    }

    func testFormatsRemainingShort() {
        XCTAssertEqual(PrayerScheduleHelper.formatRemainingShort(0), "Maintenant")
        XCTAssertEqual(PrayerScheduleHelper.formatRemainingShort(55 * 60_000), "55m")
        XCTAssertEqual(PrayerScheduleHelper.formatRemainingShort((8 * 60 + 5) * 60_000), "8h05")
    }

    func testDecodesAndroidIdenticalPrayerPayloadWithDefaults() throws {
        let json = """
        {"updatedAt":1700000000000,"locationLabel":"Paris, France","reminderMinutesBefore":10,
         "days":[{"date":"2026-12-14","fajr":1,"sunrise":2,"dhuhr":3,"asr":4,"maghrib":5,"isha":6,
                  "times":{"Fajr":"05:55","Sunrise":"06:45","Dhuhr":"12:26","Asr":"15:43","Maghrib":"18:08","Isha":"18:58"}}]}
        """
        let payload = try JSONDecoder().decode(PrayerSchedulePayload.self, from: Data(json.utf8))
        XCTAssertEqual(payload.locationLabel, "Paris, France")
        XCTAssertEqual(payload.sleepWakeEnabled, true)
        XCTAssertEqual(payload.sleepWakeDelayMinutes, 20)
        XCTAssertEqual(payload.sleepWakePrayers, ["Fajr"])
        XCTAssertEqual(payload.days.count, 1)
        XCTAssertEqual(payload.days[0].orderedEntries().map(\.name), ["Fajr", "Shuruq", "Dhuhr", "Asr", "Maghrib", "Isha"])
    }

    func testParsesZikrConfigWithNumericAndLegacySensitivity() {
        let numeric = ZikrConfigPayload.parse(json: #"{"updatedAt":5,"tapSensitivity":73,"items":[{"id":"a","label":"A","defaultTarget":10}]}"#)
        XCTAssertEqual(numeric?.tapSensitivity, 73)
        XCTAssertEqual(numeric?.items.first?.arabic, "A")
        XCTAssertEqual(numeric?.items.first?.defaultTarget, 10)

        let legacy = ZikrConfigPayload.parse(json: #"{"tapSensitivity":"high","items":[]}"#)
        XCTAssertEqual(legacy?.tapSensitivity, TapSensitivity.high)
        XCTAssertEqual(legacy?.items.count, 3)

        XCTAssertNil(ZikrConfigPayload.parse(json: "not-json"))
    }

    func testSleepClassifierIsSafetyFirst() {
        XCTAssertEqual(SleepMotionClassifier.evaluate(markedAwakeAfterPrayer: true, stepsDeltaSincePrayer: nil, activeAccelRatio: 0, meanLinearAccel: 0), .awake)
        XCTAssertEqual(SleepMotionClassifier.evaluate(markedAwakeAfterPrayer: false, stepsDeltaSincePrayer: 12, activeAccelRatio: 0, meanLinearAccel: 0), .awake)
        XCTAssertEqual(SleepMotionClassifier.evaluate(markedAwakeAfterPrayer: false, stepsDeltaSincePrayer: nil, activeAccelRatio: 0.2, meanLinearAccel: 0), .awake)
        XCTAssertEqual(SleepMotionClassifier.evaluate(markedAwakeAfterPrayer: false, stepsDeltaSincePrayer: 11, activeAccelRatio: 0.05, meanLinearAccel: 0.1), .sleeping)
    }
}
