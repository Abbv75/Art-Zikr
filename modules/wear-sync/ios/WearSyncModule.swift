import ExpoModulesCore
import Foundation
import WatchConnectivity

/// iOS counterpart of Android `WearSyncModule` using WatchConnectivity (`WCSession`).
/// Keeps one application context dictionary keyed by path (`/prayer/schedule`, `/zikr/config`)
/// so both payloads remain independently updatable, matching Wearable DataClient semantics.
public final class WearSyncModule: Module {
  private static let pendingSessionsKey = "art_zikr_pending_watch_sessions"
  private static let contextLock = NSLock()
  private var latestContextByPath: [String: String] = [:]
  private lazy var sessionProxy = WatchSessionDelegateProxy { [weak self] payload in
    self?.handleIncomingZikrPayload(payload)
  }

  public func definition() -> ModuleDefinition {
    Name("WearSync")

    Events(
      "onZikrSessionReceived",
      "onQuranPlaybackState",
      "onQuranTransferProgress",
      "onWatchQuranCatalogUpdated",
      "onFastingResponseReceived"
    )

    OnCreate {
      self.activateSessionIfSupported()
    }

    AsyncFunction("getConnectedWatchName") { () -> String? in
      guard WCSession.isSupported() else { return nil }
      let session = WCSession.default
      self.activateSessionIfSupported()
      guard session.activationState == .activated else { return nil }
      guard session.isPaired, session.isWatchAppInstalled else { return nil }
      return "Apple Watch"
    }

    AsyncFunction("putDataItem") { (path: String, jsonPayload: String) -> Bool in
      guard WCSession.isSupported() else { return false }
      let session = WCSession.default
      self.activateSessionIfSupported()

      Self.contextLock.lock()
      // Preserve other paths in the single WCSession applicationContext dictionary.
      var merged = session.applicationContext as? [String: String] ?? [:]
      for (k, v) in self.latestContextByPath {
        merged[k] = v
      }
      merged[path] = jsonPayload
      merged["_updatedAt"] = String(Int64(Date().timeIntervalSince1970 * 1000))
      self.latestContextByPath = merged
      Self.contextLock.unlock()

      do {
        try session.updateApplicationContext(merged)
        return true
      } catch {
        return false
      }
    }

    AsyncFunction("flushPendingSessions") { () -> [String] in
      let defaults = UserDefaults.standard
      let pending = defaults.stringArray(forKey: Self.pendingSessionsKey) ?? []
      if !pending.isEmpty {
        defaults.removeObject(forKey: Self.pendingSessionsKey)
      }
      return pending
    }

    // --- Quran & Fasting stubs (Android-only features) ---
    AsyncFunction("quranPlay") { (_: String) -> Bool in false }
    AsyncFunction("quranTogglePlayPause") { () -> Bool in false }
    AsyncFunction("quranStop") { () -> Bool in false }
    AsyncFunction("quranNextAyah") { () -> Bool in false }
    AsyncFunction("quranPreviousAyah") { () -> Bool in false }
    AsyncFunction("quranJumpAyah") { (_: Int) -> Bool in false }
    AsyncFunction("quranUpdateHifz") { (_: Int, _: Int, _: Int, _: String) -> Bool in false }
    AsyncFunction("quranGetState") { () -> String in "{}" }
    AsyncFunction("quranListDownloaded") { () -> String in "[]" }
    AsyncFunction("quranDownloadSurah") { (_: String, _: Int, _: Int) -> Bool in false }
    AsyncFunction("quranDeleteSurah") { (_: String, _: Int) -> Bool in false }
    AsyncFunction("quranSendSurahToWatch") { (_: String, _: Int, _: Int) -> Bool in false }
    AsyncFunction("quranGetWatchCatalog") { () -> String in "[]" }
    AsyncFunction("quranDeleteFromWatch") { (_: String, _: Int) -> Bool in false }
    AsyncFunction("flushPendingFastingResponses") { () -> [String] in [] }
    AsyncFunction("sendTestFastingPrompt") { (_: String) -> Bool in false }
  }

  private func activateSessionIfSupported() {
    guard WCSession.isSupported() else { return }
    let session = WCSession.default
    if session.delegate !== sessionProxy {
      session.delegate = sessionProxy
    }
    if session.activationState != .activated {
      session.activate()
    }
  }

  private func handleIncomingZikrPayload(_ payload: String) {
    // Persist in case JS is not yet mounted; `flushPendingSessions` drains on mount.
    let defaults = UserDefaults.standard
    var pending = defaults.stringArray(forKey: Self.pendingSessionsKey) ?? []
    pending.append(payload)
    defaults.set(pending, forKey: Self.pendingSessionsKey)

    sendEvent("onZikrSessionReceived", ["payload": payload])
  }
}

private final class WatchSessionDelegateProxy: NSObject, WCSessionDelegate {
  private let onZikrPayload: (String) -> Void

  init(onZikrPayload: @escaping (String) -> Void) {
    self.onZikrPayload = onZikrPayload
  }

  func session(
    _ session: WCSession,
    activationDidCompleteWith activationState: WCSessionActivationState,
    error: Error?
  ) {}

  func sessionDidBecomeInactive(_ session: WCSession) {}

  func sessionDidDeactivate(_ session: WCSession) {
    session.activate()
  }

  func session(_ session: WCSession, didReceiveUserInfo userInfo: [String: Any] = [:]) {
    forwardIfZikr(userInfo)
  }

  func session(_ session: WCSession, didReceiveMessage message: [String: Any]) {
    forwardIfZikr(message)
  }

  private func forwardIfZikr(_ dict: [String: Any]) {
    guard
      let type = dict["type"] as? String,
      type == "zikr_session",
      let payload = dict["payload"] as? String
    else { return }
    onZikrPayload(payload)
  }
}
