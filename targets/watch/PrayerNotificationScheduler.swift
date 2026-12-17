import Foundation
import UserNotifications

/// Schedules up to ~56 local watchOS notifications (within the 64 pending limit)
/// covering upcoming prayer alerts, reminders, sleep-wake fallback alerts, and a nightly arming prompt.
enum PrayerNotificationScheduler {
    private static let maxNotifications = 56
    private static let categoryPrayer = "PRAYER_ALERT"
    private static let categoryWake = "SLEEP_WAKE_ALERT"

    static func requestPermissionIfNeeded() {
        let center = UNUserNotificationCenter.current()
        center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
    }

    static func rescheduleUpcoming(payload: PrayerSchedulePayload?) {
        let center = UNUserNotificationCenter.current()
        center.removeAllPendingNotificationRequests()
        guard let payload, !payload.days.isEmpty else { return }

        let now = Date()
        var requests: [UNNotificationRequest] = []

        for day in payload.days {
            for entry in day.alertableEntries() {
                if requests.count >= maxNotifications { break }
                let prayerDate = Date(timeIntervalSince1970: Double(entry.epochMs) / 1000.0)

                if payload.reminderMinutesBefore > 0 {
                    let reminderDate = prayerDate.addingTimeInterval(-Double(payload.reminderMinutesBefore * 60))
                    if reminderDate > now {
                        let content = UNMutableNotificationContent()
                        content.title = "\(entry.name) dans \(payload.reminderMinutesBefore) min"
                        content.body = "Préparez-vous pour la prière (\(entry.timeLabel))."
                        content.sound = .default
                        content.interruptionLevel = .timeSensitive
                        requests.append(makeRequest(id: "rem_\(day.date)_\(entry.name)", date: reminderDate, content: content))
                    }
                }

                if prayerDate > now, requests.count < maxNotifications {
                    let content = UNMutableNotificationContent()
                    content.title = "Heure de \(entry.name)"
                    content.body = "\(entry.timeLabel) · \(payload.locationLabel)"
                    content.sound = .default
                    content.interruptionLevel = .timeSensitive
                    content.categoryIdentifier = categoryPrayer
                    requests.append(makeRequest(id: "pray_\(day.date)_\(entry.name)", date: prayerDate, content: content))
                }

                if payload.sleepWakeEnabled,
                   payload.sleepWakePrayers.contains(entry.name),
                   requests.count < maxNotifications {
                    let wakeDate = prayerDate.addingTimeInterval(Double(payload.sleepWakeDelayMinutes * 60))
                    if wakeDate > now {
                        let content = UNMutableNotificationContent()
                        content.title = "Réveil \(entry.name)"
                        content.body = "Il est temps de prier \(entry.name) (\(entry.timeLabel))."
                        content.sound = .defaultCritical
                        content.interruptionLevel = .timeSensitive
                        content.categoryIdentifier = categoryWake
                        requests.append(makeRequest(id: "wake_\(day.date)_\(entry.name)", date: wakeDate, content: content))
                    }
                }
            }
            if requests.count >= maxNotifications { break }
        }

        // Daily evening prompt at 21:30 reminding user to arm the smart-alarm if sleep-wake is enabled.
        if payload.sleepWakeEnabled, requests.count < maxNotifications {
            var dc = DateComponents()
            dc.hour = 21
            dc.minute = 30
            let content = UNMutableNotificationContent()
            content.title = "Réveil anti-sommeil Art Zikr"
            content.body = "Ouvrez l'app sur la montre pour armer le réveil de Fajr."
            content.sound = .default
            let trigger = UNCalendarNotificationTrigger(dateMatching: dc, repeats: true)
            requests.append(UNNotificationRequest(identifier: "nightly_arm_prompt", content: content, trigger: trigger))
        }

        for req in requests {
            center.add(req, withCompletionHandler: nil)
        }
    }

    private static func makeRequest(id: String, date: Date, content: UNMutableNotificationContent) -> UNNotificationRequest {
        let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute, .second], from: date)
        let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
        return UNNotificationRequest(identifier: id, content: content, trigger: trigger)
    }
}
