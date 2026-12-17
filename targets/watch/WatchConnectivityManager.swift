import Foundation
import WatchConnectivity

/// Watch-side `WCSessionDelegate`: receives `/prayer/schedule` & `/zikr/config` from the iPhone
/// and transfers completed Zikr sessions back via `transferUserInfo`.
final class WatchConnectivityManager: NSObject, ObservableObject, WCSessionDelegate {
    @Published private(set) var isReachable = false
    var onDataSynced: (() -> Void)?

    func activate() {
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        session.delegate = self
        session.activate()
        applyContext(session.receivedApplicationContext)
    }

    func sendZikrSession(_ record: ZikrSessionRecord) {
        guard WCSession.isSupported(), let data = try? JSONEncoder().encode(record),
              let json = String(data: data, encoding: .utf8)
        else { return }

        WCSession.default.transferUserInfo([
            "type": "zikr_session",
            "payload": json,
        ])
    }

    // MARK: - WCSessionDelegate

    func session(
        _ session: WCSession,
        activationDidCompleteWith activationState: WCSessionActivationState,
        error: Error?
    ) {
        DispatchQueue.main.async {
            self.isReachable = session.isReachable
            self.applyContext(session.receivedApplicationContext)
        }
    }

    func sessionReachabilityDidChange(_ session: WCSession) {
        DispatchQueue.main.async {
            self.isReachable = session.isReachable
        }
    }

    func session(_ session: WCSession, didReceiveApplicationContext applicationContext: [String: Any]) {
        applyContext(applicationContext)
    }

    private func applyContext(_ context: [String: Any]) {
        var changed = false
        if let prayerJson = context["/prayer/schedule"] as? String {
            WatchStorage.savePrayerPayloadJSON(prayerJson)
            PrayerNotificationScheduler.rescheduleUpcoming(payload: WatchStorage.loadPrayerPayload())
            changed = true
        }
        if let zikrJson = context["/zikr/config"] as? String {
            WatchStorage.saveZikrConfigJSON(zikrJson)
            changed = true
        }
        if changed {
            DispatchQueue.main.async {
                self.onDataSynced?()
            }
        }
    }
}
