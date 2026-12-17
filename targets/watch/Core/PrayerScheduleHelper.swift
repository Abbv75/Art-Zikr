import Foundation

struct NextPrayerInfo: Equatable {
    let entry: PrayerEntry
    let date: String
    let remainingMs: Int64
}

enum PrayerScheduleHelper {
    static func nowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    /// Today's schedule in the device time zone (falls back to the first day).
    static func findDaySchedule(_ payload: PrayerSchedulePayload?, nowMs: Int64 = PrayerScheduleHelper.nowMs()) -> PrayerDaySchedule? {
        guard let payload, !payload.days.isEmpty else { return nil }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        let todayIso = formatter.string(from: Date(timeIntervalSince1970: Double(nowMs) / 1000))
        return payload.days.first { $0.date == todayIso } ?? payload.days.first
    }

    static func findNextPrayer(days: [PrayerDaySchedule], nowMs: Int64 = PrayerScheduleHelper.nowMs(), includeSunrise: Bool = true) -> NextPrayerInfo? {
        for day in days {
            let candidates = includeSunrise ? day.orderedEntries() : day.alertableEntries()
            if let entry = candidates.first(where: { $0.epochMs > nowMs }) {
                return NextPrayerInfo(entry: entry, date: day.date, remainingMs: entry.epochMs - nowMs)
            }
        }
        return nil
    }

    static func formatRemainingShort(_ remainingMs: Int64) -> String {
        if remainingMs <= 0 { return "Maintenant" }
        let totalMinutes = remainingMs / 60_000
        let hours = totalMinutes / 60
        let minutes = totalMinutes % 60
        return hours > 0 ? "\(hours)h" + String(format: "%02d", minutes) : "\(minutes)m"
    }
}
