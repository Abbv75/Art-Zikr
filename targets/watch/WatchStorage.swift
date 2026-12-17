import Foundation
import WidgetKit

/// Persistent watch-side storage backed by the App Group so WidgetKit extensions read the exact same data.
enum WatchStorage {
    static let appGroupId = "group.com.prayerwatch.app"

    private static let keyPrayerJSON = "prayer_payload_json"
    private static let keyZikrConfigJSON = "zikr_config_json"
    private static let keySensitivityOverride = "sensitivity_level_override"
    private static let keyLastAwakeMs = "last_awake_ms"
    private static let keyArmedWakeTargetMs = "armed_wake_target_ms"
    private static let keyArmedWakePrayerName = "armed_wake_prayer_name"

    private static var defaults: UserDefaults {
        UserDefaults(suiteName: appGroupId) ?? .standard
    }

    static func savePrayerPayloadJSON(_ json: String) {
        defaults.set(json, forKey: keyPrayerJSON)
        WidgetCenter.shared.reloadAllTimelines()
    }

    static func loadPrayerPayload() -> PrayerSchedulePayload? {
        guard let raw = defaults.string(forKey: keyPrayerJSON), let data = raw.data(using: .utf8) else {
            return nil
        }
        return try? JSONDecoder().decode(PrayerSchedulePayload.self, from: data)
    }

    static func saveZikrConfigJSON(_ json: String) {
        defaults.set(json, forKey: keyZikrConfigJSON)
        defaults.removeObject(forKey: keySensitivityOverride)
    }

    static func loadZikrConfig() -> ZikrConfigPayload {
        let overrideLevel = defaults.object(forKey: keySensitivityOverride) != nil
            ? TapSensitivity.clamp(defaults.integer(forKey: keySensitivityOverride))
            : nil

        guard let raw = defaults.string(forKey: keyZikrConfigJSON), var parsed = ZikrConfigPayload.parse(json: raw) else {
            var fallback = ZikrConfigPayload.default
            if let overrideLevel { fallback.tapSensitivity = overrideLevel }
            return fallback
        }
        if let overrideLevel {
            parsed.tapSensitivity = overrideLevel
        }
        return parsed
    }

    static func saveSensitivityOverride(_ level: Int) {
        defaults.set(TapSensitivity.clamp(level), forKey: keySensitivityOverride)
    }

    static func markUserAwake(nowMs: Int64 = PrayerScheduleHelper.nowMs()) {
        defaults.set(nowMs, forKey: keyLastAwakeMs)
    }

    static func lastAwakeMs() -> Int64 {
        Int64(defaults.integer(forKey: keyLastAwakeMs))
    }

    static func saveArmedWake(targetMs: Int64?, prayerName: String?) {
        if let targetMs, let prayerName {
            defaults.set(Double(targetMs), forKey: keyArmedWakeTargetMs)
            defaults.set(prayerName, forKey: keyArmedWakePrayerName)
        } else {
            defaults.removeObject(forKey: keyArmedWakeTargetMs)
            defaults.removeObject(forKey: keyArmedWakePrayerName)
        }
    }

    static func loadArmedWake() -> (targetMs: Int64, prayerName: String)? {
        let ts = defaults.double(forKey: keyArmedWakeTargetMs)
        guard ts > 0, let name = defaults.string(forKey: keyArmedWakePrayerName) else { return nil }
        return (Int64(ts), name)
    }
}
