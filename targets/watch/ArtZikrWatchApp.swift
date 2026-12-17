import SwiftUI

@main
struct ArtZikrWatchApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.isLuminanceReduced) private var isLuminanceReduced

    @StateObject private var connectivity: WatchConnectivityManager
    @StateObject private var runtime: ExtendedRuntimeController
    @StateObject private var zikrManager: ZikrSessionManager
    @StateObject private var sleepWakeService: SleepWakeService

    @State private var route: AppRoute = .prayers
    @State private var prayerPayload: PrayerSchedulePayload? = WatchStorage.loadPrayerPayload()
    @State private var zikrSettingsVisible = false

    enum AppRoute { case prayers, zikr }

    init() {
        let conn = WatchConnectivityManager()
        let rt = ExtendedRuntimeController()
        let zikr = ZikrSessionManager(connectivity: conn, runtime: rt)
        let wake = SleepWakeService(runtime: rt)
        _connectivity = StateObject(wrappedValue: conn)
        _runtime = StateObject(wrappedValue: rt)
        _zikrManager = StateObject(wrappedValue: zikr)
        _sleepWakeService = StateObject(wrappedValue: wake)
    }

    var body: some Scene {
        WindowGroup {
            Group {
                if sleepWakeService.state.ringing {
                    AlarmView(prayerName: sleepWakeService.state.ringingPrayerName ?? "Prière") {
                        sleepWakeService.dismissRinging()
                        route = .prayers
                    }
                } else if route == .zikr {
                    #if targetEnvironment(simulator)
                    ZikrView(
                        state: zikrManager.state,
                        isLuminanceReduced: isLuminanceReduced,
                        onStartSession: { zikrManager.startSession() },
                        onStopAndSave: { zikrManager.stopAndSave() },
                        onFinishToHome: {
                            zikrManager.dismissCompleted()
                            route = .prayers
                        },
                        onReset: { zikrManager.reset() },
                        onTouchTap: { zikrManager.recordTouchTap() },
                        onToggleSensor: { zikrManager.toggleSensor() },
                        onSensitivityChanged: { zikrManager.setSensitivity($0) },
                        onResetTestCounter: { zikrManager.resetTestCounter() },
                        onSelectZikr: { zikrManager.selectZikr($0) },
                        onOpenPrayers: { route = .prayers },
                        onSettingsPageChanged: { zikrSettingsVisible = $0 },
                        onSimulateSensorTap: { count in zikrManager.simulateSensorTap(count: count) }
                    )
                    #else
                    ZikrView(
                        state: zikrManager.state,
                        isLuminanceReduced: isLuminanceReduced,
                        onStartSession: { zikrManager.startSession() },
                        onStopAndSave: { zikrManager.stopAndSave() },
                        onFinishToHome: {
                            zikrManager.dismissCompleted()
                            route = .prayers
                        },
                        onReset: { zikrManager.reset() },
                        onTouchTap: { zikrManager.recordTouchTap() },
                        onToggleSensor: { zikrManager.toggleSensor() },
                        onSensitivityChanged: { zikrManager.setSensitivity($0) },
                        onResetTestCounter: { zikrManager.resetTestCounter() },
                        onSelectZikr: { zikrManager.selectZikr($0) },
                        onOpenPrayers: { route = .prayers },
                        onSettingsPageChanged: { zikrSettingsVisible = $0 }
                    )
                    #endif
                } else {
                    PrayerView(
                        payload: prayerPayload,
                        wakeState: sleepWakeService.state,
                        onOpenZikr: { route = .zikr },
                        onToggleArmWake: {
                            if sleepWakeService.state.armed {
                                sleepWakeService.disarm()
                            } else {
                                sleepWakeService.armNextWake(payload: prayerPayload)
                            }
                        }
                    )
                }
            }
            .onAppear {
                connectivity.onDataSynced = {
                    prayerPayload = WatchStorage.loadPrayerPayload()
                    zikrManager.reloadConfig()
                }
                zikrManager.onNavigateToZikr = { route = .zikr }
                zikrManager.onNavigateToPrayers = { route = .prayers }
                connectivity.activate()
                PrayerNotificationScheduler.requestPermissionIfNeeded()
                PrayerNotificationScheduler.rescheduleUpcoming(payload: prayerPayload)
                updateForegroundMode()
            }
            .onOpenURL { url in
                if url.host == "zikr" || url.path.contains("zikr") {
                    route = .zikr
                } else {
                    route = .prayers
                }
            }
            .onChange(of: scenePhase) { _, _ in updateForegroundMode() }
            .onChange(of: route) { _, _ in updateForegroundMode() }
            .onChange(of: zikrSettingsVisible) { _, _ in updateForegroundMode() }
            .onChange(of: isLuminanceReduced) { _, _ in updateForegroundMode() }
            .onChange(of: sleepWakeService.state.ringing) { _, _ in updateForegroundMode() }
        }
    }

    private func updateForegroundMode() {
        let mode: WatchForegroundMode
        if scenePhase != .active || isLuminanceReduced || sleepWakeService.state.ringing {
            mode = .hidden
        } else if route == .zikr && zikrSettingsVisible {
            mode = .zikrSettings
        } else if route == .zikr {
            mode = .zikrCounter
        } else {
            mode = .prayers
        }
        zikrManager.setForegroundMode(mode)
    }
}
