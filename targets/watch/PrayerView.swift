import SwiftUI

struct PrayerView: View {
    let payload: PrayerSchedulePayload?
    let wakeState: WakeAlarmState
    let onOpenZikr: () -> Void
    let onToggleArmWake: () -> Void

    @State private var page = 0

    var body: some View {
        let nowMs = PrayerScheduleHelper.nowMs()
        let next = payload.flatMap { PrayerScheduleHelper.findNextPrayer(days: $0.days, nowMs: nowMs) }
        let today = PrayerScheduleHelper.findDaySchedule(payload, nowMs: nowMs)

        TabView(selection: $page) {
            // Page 0: Prochaine prière + CTA Zikiri + Armement réveil
            VStack(spacing: 6) {
                HStack(spacing: 4) {
                    Image(systemName: "moon.stars.fill")
                        .font(.system(size: 10))
                        .foregroundColor(WatchPalette.gold)
                    Text(payload?.locationLabel ?? "En attente de synchro")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(WatchPalette.textSecondary)
                        .lineLimit(1)
                }

                Spacer(minLength: 2)

                if let next {
                    Text(next.entry.name)
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(WatchPalette.primary)
                    Text(next.entry.timeLabel)
                        .font(.system(size: 38, weight: .bold, design: .rounded))
                        .monospacedDigit()
                        .foregroundColor(WatchPalette.textPrimary)
                    Text("Dans \(PrayerScheduleHelper.formatRemainingShort(next.remainingMs))")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(WatchPalette.primarySoft)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 3)
                        .background(WatchPalette.surfaceActive)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(WatchPalette.primary.opacity(0.35), lineWidth: 1))
                } else {
                    Text("Synchronisez depuis\nl'app iPhone")
                        .font(.system(size: 13))
                        .multilineTextAlignment(.center)
                        .foregroundColor(WatchPalette.textPrimary)
                }

                Spacer(minLength: 2)

                Button(action: onOpenZikr) {
                    HStack(spacing: 6) {
                        Image(systemName: "sparkles")
                            .font(.system(size: 11, weight: .bold))
                        Text("Zikiri Meter")
                            .font(.system(size: 13, weight: .bold))
                    }
                    .foregroundColor(WatchPalette.background)
                    .frame(maxWidth: .infinity)
                    .frame(height: 36)
                    .background(WatchPalette.primary)
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                .primaryDoubleTapShortcut()

                if payload?.sleepWakeEnabled == true {
                    Button(action: onToggleArmWake) {
                        HStack(spacing: 4) {
                            Image(systemName: wakeState.armed ? "alarm.fill" : "alarm")
                                .font(.system(size: 10))
                            Text(wakeState.armed ? "Réveil \(wakeState.armedPrayerName ?? "") armé" : "Armer le réveil")
                                .font(.system(size: 10, weight: .semibold))
                        }
                        .foregroundColor(wakeState.armed ? WatchPalette.gold : WatchPalette.textSecondary)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(WatchPalette.background)
            .tag(0)

            // Page 1: Horaires du jour
            ScrollView {
                VStack(spacing: 6) {
                    Text("Horaires du jour")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(WatchPalette.gold)
                        .padding(.top, 4)

                    if let today {
                        ForEach(today.orderedEntries(), id: \.name) { entry in
                            let isNext = next?.entry.name == entry.name && next?.date == today.date
                            HStack {
                                Text(entry.name)
                                    .font(.system(size: 12, weight: isNext ? .bold : .medium))
                                    .foregroundColor(isNext ? WatchPalette.primarySoft : WatchPalette.textPrimary)
                                Spacer()
                                Text(entry.timeLabel)
                                    .font(.system(size: 12, weight: .bold))
                                    .monospacedDigit()
                                    .foregroundColor(isNext ? WatchPalette.gold : WatchPalette.textSecondary)
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(isNext ? WatchPalette.surfaceActive : WatchPalette.surface)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(isNext ? WatchPalette.primary.opacity(0.4) : WatchPalette.borderSubtle, lineWidth: 1)
                            )
                        }
                    } else {
                        Text("Aucun horaire")
                            .font(.system(size: 12))
                            .foregroundColor(WatchPalette.textSecondary)
                    }
                }
                .padding(.horizontal, 10)
                .padding(.bottom, 12)
            }
            .background(WatchPalette.background)
            .tag(1)
        }
        .tabViewStyle(.verticalPage)
    }
}
