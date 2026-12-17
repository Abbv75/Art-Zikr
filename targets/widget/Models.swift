import Foundation

/// Continuous finger-tap sensitivity (1 = very firm … 100 = very light), identical scale to the Android watch app.
enum TapSensitivity {
    static let min = 1
    static let max = 100
    static let low = 25
    static let medium = 60
    static let high = 90

    static func clamp(_ level: Int) -> Int {
        Swift.min(Swift.max(level, min), max)
    }

    /// Accepts legacy preset strings ("low" / "medium" / "high"), numeric strings, or numbers.
    static func fromWire(_ raw: Any?) -> Int {
        switch raw {
        case let n as Int:
            return clamp(n)
        case let d as Double:
            return clamp(Int(d.rounded()))
        case let s as String:
            switch s.trimmingCharacters(in: .whitespaces).lowercased() {
            case "low": return low
            case "medium": return medium
            case "high": return high
            case let other: return clamp(Int(other) ?? medium)
            }
        default:
            return medium
        }
    }

    static func label(for level: Int) -> String {
        switch level {
        case ..<35: return "Ferme"
        case ..<75: return "Équilibrée"
        default: return "Légère"
        }
    }
}

struct PrayerEntry: Equatable {
    let name: String
    let timeLabel: String
    let epochMs: Int64
}

struct PrayerDaySchedule: Codable, Equatable {
    let date: String
    let fajr: Int64
    let sunrise: Int64
    let dhuhr: Int64
    let asr: Int64
    let maghrib: Int64
    let isha: Int64
    let times: [String: String]

    func orderedEntries() -> [PrayerEntry] {
        [
            PrayerEntry(name: "Fajr", timeLabel: times["Fajr"] ?? "--:--", epochMs: fajr),
            PrayerEntry(name: "Shuruq", timeLabel: times["Sunrise"] ?? "--:--", epochMs: sunrise),
            PrayerEntry(name: "Dhuhr", timeLabel: times["Dhuhr"] ?? "--:--", epochMs: dhuhr),
            PrayerEntry(name: "Asr", timeLabel: times["Asr"] ?? "--:--", epochMs: asr),
            PrayerEntry(name: "Maghrib", timeLabel: times["Maghrib"] ?? "--:--", epochMs: maghrib),
            PrayerEntry(name: "Isha", timeLabel: times["Isha"] ?? "--:--", epochMs: isha),
        ]
    }

    func alertableEntries() -> [PrayerEntry] {
        [
            PrayerEntry(name: "Fajr", timeLabel: times["Fajr"] ?? "--:--", epochMs: fajr),
            PrayerEntry(name: "Dhuhr", timeLabel: times["Dhuhr"] ?? "--:--", epochMs: dhuhr),
            PrayerEntry(name: "Asr", timeLabel: times["Asr"] ?? "--:--", epochMs: asr),
            PrayerEntry(name: "Maghrib", timeLabel: times["Maghrib"] ?? "--:--", epochMs: maghrib),
            PrayerEntry(name: "Isha", timeLabel: times["Isha"] ?? "--:--", epochMs: isha),
        ]
    }
}

struct PrayerSchedulePayload: Codable, Equatable {
    var updatedAt: Int64
    var locationLabel: String
    var reminderMinutesBefore: Int
    var sleepWakeEnabled: Bool
    var sleepWakeDelayMinutes: Int
    var sleepWakePrayers: [String]
    var days: [PrayerDaySchedule]

    init(
        updatedAt: Int64 = 0,
        locationLabel: String = "Synchronisé",
        reminderMinutesBefore: Int = 10,
        sleepWakeEnabled: Bool = true,
        sleepWakeDelayMinutes: Int = 20,
        sleepWakePrayers: [String] = ["Fajr"],
        days: [PrayerDaySchedule] = []
    ) {
        self.updatedAt = updatedAt
        self.locationLabel = locationLabel
        self.reminderMinutesBefore = reminderMinutesBefore
        self.sleepWakeEnabled = sleepWakeEnabled
        self.sleepWakeDelayMinutes = Swift.max(1, sleepWakeDelayMinutes)
        self.sleepWakePrayers = sleepWakePrayers
        self.days = days
    }

    /// Tolerant decoding: every field except `days` falls back to the Android defaults.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.init(
            updatedAt: (try? c.decode(Int64.self, forKey: .updatedAt)) ?? 0,
            locationLabel: (try? c.decode(String.self, forKey: .locationLabel)) ?? "Synchronisé",
            reminderMinutesBefore: (try? c.decode(Int.self, forKey: .reminderMinutesBefore)) ?? 10,
            sleepWakeEnabled: (try? c.decode(Bool.self, forKey: .sleepWakeEnabled)) ?? true,
            sleepWakeDelayMinutes: (try? c.decode(Int.self, forKey: .sleepWakeDelayMinutes)) ?? 20,
            sleepWakePrayers: ((try? c.decode([String].self, forKey: .sleepWakePrayers)) ?? ["Fajr"])
                .filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty },
            days: (try? c.decode([PrayerDaySchedule].self, forKey: .days)) ?? []
        )
    }
}

struct ZikrItem: Codable, Equatable {
    let id: String
    let label: String
    let arabic: String
    let defaultTarget: Int

    init(id: String, label: String, arabic: String, defaultTarget: Int) {
        self.id = id
        self.label = label
        self.arabic = arabic
        self.defaultTarget = defaultTarget
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let id = try c.decode(String.self, forKey: .id)
        let label = try c.decode(String.self, forKey: .label)
        self.init(
            id: id,
            label: label,
            arabic: (try? c.decode(String.self, forKey: .arabic)) ?? label,
            defaultTarget: (try? c.decode(Int.self, forKey: .defaultTarget)) ?? 33
        )
    }
}

let defaultZikrItems: [ZikrItem] = [
    ZikrItem(id: "subhanallah", label: "SubhanAllah", arabic: "سبحان الله", defaultTarget: 33),
    ZikrItem(id: "alhamdulillah", label: "Alhamdulillah", arabic: "الحمد لله", defaultTarget: 33),
    ZikrItem(id: "allahuakbar", label: "Allahu Akbar", arabic: "الله أكبر", defaultTarget: 33),
]

struct ZikrConfigPayload: Equatable {
    var updatedAt: Int64
    var tapSensitivity: Int
    var items: [ZikrItem]

    static let `default` = ZikrConfigPayload(updatedAt: 0, tapSensitivity: TapSensitivity.medium, items: defaultZikrItems)

    /// Parses the JSON pushed by the phone. `tapSensitivity` may be a legacy preset string or a 1…100 number.
    static func parse(json: String) -> ZikrConfigPayload? {
        guard
            let data = json.data(using: .utf8),
            let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        else { return nil }

        let rawItems = (root["items"] as? [[String: Any]]) ?? []
        let items: [ZikrItem] = rawItems.compactMap { obj in
            guard let id = obj["id"] as? String, let label = obj["label"] as? String else { return nil }
            let target = (obj["defaultTarget"] as? Int) ?? Int((obj["defaultTarget"] as? Double) ?? 33)
            return ZikrItem(id: id, label: label, arabic: (obj["arabic"] as? String) ?? label, defaultTarget: target)
        }
        return ZikrConfigPayload(
            updatedAt: (root["updatedAt"] as? NSNumber)?.int64Value ?? 0,
            tapSensitivity: TapSensitivity.fromWire(root["tapSensitivity"]),
            items: items.isEmpty ? defaultZikrItems : items
        )
    }
}

struct ZikrSessionRecord: Codable, Equatable {
    let id: String
    let zikrId: String
    let zikrLabel: String
    let count: Int
    let target: Int
    let source: String
    let startedAt: Int64
    let endedAt: Int64
}
