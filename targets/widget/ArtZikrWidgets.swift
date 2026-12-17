import SwiftUI
import WidgetKit

struct NextPrayerEntry: TimelineEntry {
    let date: Date
    let prayerName: String
    let prayerTime: String
    let location: String
    let prayerDate: Date?
}

struct NextPrayerProvider: TimelineProvider {
    private static let appGroupId = "group.com.prayerwatch.app"
    private static let keyPrayerJSON = "prayer_payload_json"

    func placeholder(in context: Context) -> NextPrayerEntry {
        NextPrayerEntry(date: Date(), prayerName: "Dhuhr", prayerTime: "13:15", location: "Paris", prayerDate: nil)
    }

    func getSnapshot(in context: Context, completion: @escaping (NextPrayerEntry) -> Void) {
        completion(entry(at: Date(), payload: loadPayload()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<NextPrayerEntry>) -> Void) {
        let payload = loadPayload()
        let now = Date()
        var entries: [NextPrayerEntry] = [entry(at: now, payload: payload)]

        if let payload {
            // One timeline entry per upcoming prayer transition in the next 48h so the widget updates on time with zero polling.
            let horizon = now.addingTimeInterval(48 * 3600)
            for day in payload.days {
                for p in day.orderedEntries() {
                    let switchAt = Date(timeIntervalSince1970: Double(p.epochMs) / 1000.0).addingTimeInterval(1)
                    if switchAt > now && switchAt <= horizon {
                        entries.append(entry(at: switchAt, payload: payload))
                    }
                }
            }
        }

        let policy: TimelineReloadPolicy = .atEnd
        completion(Timeline(entries: entries, policy: policy))
    }

    private func loadPayload() -> PrayerSchedulePayload? {
        let defaults = UserDefaults(suiteName: Self.appGroupId) ?? .standard
        guard let raw = defaults.string(forKey: Self.keyPrayerJSON), let data = raw.data(using: .utf8) else {
            return nil
        }
        return try? JSONDecoder().decode(PrayerSchedulePayload.self, from: data)
    }

    private func entry(at date: Date, payload: PrayerSchedulePayload?) -> NextPrayerEntry {
        let ms = Int64(date.timeIntervalSince1970 * 1000)
        if let payload, let next = PrayerScheduleHelper.findNextPrayer(days: payload.days, nowMs: ms) {
            return NextPrayerEntry(
                date: date,
                prayerName: next.entry.name,
                prayerTime: next.entry.timeLabel,
                location: payload.locationLabel,
                prayerDate: Date(timeIntervalSince1970: Double(next.entry.epochMs) / 1000.0)
            )
        }
        return NextPrayerEntry(date: date, prayerName: "Prières", prayerTime: "--:--", location: "Art Zikr", prayerDate: nil)
    }
}

struct NextPrayerWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NextPrayerEntry

    private let sage = Color(red: 0x5C / 255, green: 0xC4 / 255, blue: 0x9A / 255)
    private let gold = Color(red: 0xDF / 255, green: 0xC5 / 255, blue: 0x8E / 255)

    var body: some View {
        switch family {
        case .accessoryCircular:
            VStack(spacing: 1) {
                Text(String(entry.prayerName.prefix(4)))
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(sage)
                Text(entry.prayerTime)
                    .font(.system(size: 13, weight: .bold, design: .rounded))
                    .monospacedDigit()
            }
            .widgetURL(URL(string: "artzikr://prayers"))

        case .accessoryInline:
            Text("\(entry.prayerName) \(entry.prayerTime)")
                .widgetURL(URL(string: "artzikr://prayers"))

        case .accessoryCorner:
            Text(entry.prayerTime)
                .font(.system(size: 14, weight: .bold, design: .rounded))
                .monospacedDigit()
                .widgetLabel {
                    Text(entry.prayerName)
                }
                .widgetURL(URL(string: "artzikr://prayers"))

        default:
            // accessoryRectangular (complications + Smart Stack)
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(entry.prayerName)
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(sage)
                    Text(entry.prayerTime)
                        .font(.system(size: 22, weight: .bold, design: .rounded))
                        .monospacedDigit()
                }
                Spacer()
                Link(destination: URL(string: "artzikr://zikr")!) {
                    VStack(spacing: 2) {
                        Image(systemName: "sparkles")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(gold)
                        Text("Zikiri")
                            .font(.system(size: 9, weight: .semibold))
                            .foregroundColor(gold)
                    }
                    .padding(6)
                    .background(Color.white.opacity(0.08))
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
            .widgetURL(URL(string: "artzikr://prayers"))
        }
    }
}

@main
struct ArtZikrWidgets: WidgetBundle {
    var body: some Widget {
        NextPrayerWidget()
    }
}

struct NextPrayerWidget: Widget {
    let kind = "NextPrayerWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: NextPrayerProvider()) { entry in
            NextPrayerWidgetView(entry: entry)
                .containerBackground(.black, for: .widget)
        }
        .configurationDisplayName("Prochaine Prière")
        .description("Affiche la prochaine prière et un accès rapide au Zikiri.")
        .supportedFamilies([
            .accessoryCircular,
            .accessoryRectangular,
            .accessoryInline,
            .accessoryCorner,
        ])
    }
}
