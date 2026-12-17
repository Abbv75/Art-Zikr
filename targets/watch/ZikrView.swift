import SwiftUI

struct ZikrView: View {
    let state: ActiveZikrState
    let isLuminanceReduced: Bool
    let onStartSession: () -> Void
    let onStopAndSave: () -> Void
    let onFinishToHome: () -> Void
    let onReset: () -> Void
    let onTouchTap: () -> Void
    let onToggleSensor: () -> Void
    let onSensitivityChanged: (Int) -> Void
    let onResetTestCounter: () -> Void
    let onSelectZikr: (String) -> Void
    let onOpenPrayers: () -> Void
    let onSettingsPageChanged: (Bool) -> Void
    #if targetEnvironment(simulator)
    let onSimulateSensorTap: (Int) -> Void
    #endif

    @State private var page = 0

    var body: some View {
        if state.isCompleted {
            completionView
        } else if isLuminanceReduced {
            ambientView
        } else {
            TabView(selection: $page) {
                counterPage.tag(0)
                #if targetEnvironment(simulator)
                ZikrSettingsView(
                    state: state,
                    onToggleSensor: onToggleSensor,
                    onSensitivityChanged: onSensitivityChanged,
                    onResetTestCounter: onResetTestCounter,
                    onBackToCounter: { page = 0 },
                    onOpenPrayers: onOpenPrayers,
                    onSimulateSensorTap: { onSimulateSensorTap(1) }
                )
                .tag(1)
                #else
                ZikrSettingsView(
                    state: state,
                    onToggleSensor: onToggleSensor,
                    onSensitivityChanged: onSensitivityChanged,
                    onResetTestCounter: onResetTestCounter,
                    onBackToCounter: { page = 0 },
                    onOpenPrayers: onOpenPrayers
                )
                .tag(1)
                #endif
            }
            .tabViewStyle(.verticalPage)
            .onChange(of: page) { _, newPage in
                onSettingsPageChanged(newPage == 1)
            }
            .onDisappear {
                onSettingsPageChanged(false)
            }
        }
    }

    private var progress: CGFloat {
        guard state.target > 0 else { return 0 }
        return CGFloat(state.count) / CGFloat(state.target)
    }

    private var counterPage: some View {
        ZStack {
            WatchPalette.background.ignoresSafeArea()
            if state.target > 0 {
                progressArc(progress: progress, dimmed: false)
            }

            VStack(spacing: 4) {
                Button {
                    if !state.steps.isEmpty {
                        let next = state.steps[(state.currentStepIndex + 1) % state.steps.count]
                        onSelectZikr(next.id)
                    }
                } label: {
                    Text("\(state.zikrLabel) · \(state.zikrArabic)")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(WatchPalette.gold)
                        .lineLimit(1)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 4)
                        .background(WatchPalette.surface)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(WatchPalette.borderSubtle, lineWidth: 1))
                }
                .buttonStyle(.plain)

                Spacer(minLength: 2)

                Text("\(state.count)")
                    .font(.system(size: 52, weight: .bold, design: .rounded))
                    .monospacedDigit()
                    .foregroundColor(WatchPalette.textPrimary)
                    .contentTransition(.numericText())

                if state.target > 0 {
                    cycleDots(total: state.steps.count, completed: state.completedCycles)
                    Text(
                        (state.sessionActive || state.totalCount > 0)
                            ? "\(state.count) / \(state.target)  •  Total \(state.totalCount)"
                            : "Touchez ou triple-tap"
                    )
                    .font(.system(size: 10, weight: .medium))
                    .foregroundColor(state.sessionActive ? WatchPalette.textSecondary : WatchPalette.primarySoft)
                }

                Spacer(minLength: 2)

                HStack(spacing: 14) {
                    if state.totalCount > 0 || state.completedCycles > 0 {
                        circleButton(systemName: "checkmark", bg: WatchPalette.primary, fg: WatchPalette.background, border: WatchPalette.primarySoft, action: onStopAndSave)
                        circleButton(systemName: "arrow.counterclockwise", bg: WatchPalette.dangerSurface, fg: WatchPalette.dangerText, border: WatchPalette.dangerText.opacity(0.45), action: onReset)
                        #if targetEnvironment(simulator)
                        if state.sensorEnabled {
                            circleButton(systemName: "hand.tap.fill", bg: WatchPalette.surfaceActive, fg: WatchPalette.gold, border: WatchPalette.gold.opacity(0.5), action: { onSimulateSensorTap(1) })
                        }
                        #endif
                    } else {
                        if !state.sessionActive {
                            circleButton(systemName: "play.fill", bg: WatchPalette.primary, fg: WatchPalette.background, border: WatchPalette.primarySoft, action: onStartSession)
                        }
                        circleButton(systemName: "moon.fill", bg: WatchPalette.surface, fg: WatchPalette.gold, border: WatchPalette.borderSubtle, action: onOpenPrayers)
                        #if targetEnvironment(simulator)
                        if state.sensorEnabled {
                            circleButton(systemName: "hand.tap.fill", bg: WatchPalette.surfaceActive, fg: WatchPalette.gold, border: WatchPalette.gold.opacity(0.5), action: { onSimulateSensorTap(state.sessionActive ? 1 : 3) })
                        }
                        #endif
                    }
                }
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 12)
        }
        .contentShape(Rectangle())
        .onTapGesture {
            if !state.sessionActive { onStartSession() }
            onTouchTap()
        }
        // Native Apple Watch Double Tap (Series 9/10/Ultra 2) also increments / starts.
        .overlay(
            Button("") {
                if !state.sessionActive { onStartSession() }
                onTouchTap()
            }
            .opacity(0.01)
            .frame(width: 1, height: 1)
            .primaryDoubleTapShortcut()
        )
    }

    private var completionView: some View {
        ZStack {
            WatchPalette.background.ignoresSafeArea()
            progressArc(progress: 1, dimmed: false)
            VStack(spacing: 6) {
                Image(systemName: "moon.fill")
                    .font(.system(size: 20))
                    .foregroundColor(WatchPalette.gold)
                cycleDots(total: state.steps.count, completed: state.steps.count)
                Text("Félicitations")
                    .font(.system(size: 20, weight: .bold, design: .serif))
                    .foregroundColor(WatchPalette.gold)
                Text("\(state.totalCount) dhikr accomplis")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(WatchPalette.textPrimary)
                Button(action: onFinishToHome) {
                    Text("Retour à l'accueil")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(WatchPalette.background)
                        .padding(.horizontal, 16)
                        .frame(height: 32)
                        .background(WatchPalette.primary)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                .primaryDoubleTapShortcut()
                Text("Double-tap pour valider")
                    .font(.system(size: 9.5))
                    .foregroundColor(WatchPalette.textSecondary)
                #if targetEnvironment(simulator)
                if state.sensorEnabled {
                    Button {
                        onSimulateSensorTap(2)
                    } label: {
                        Text("Simuler 2× tap")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(WatchPalette.gold)
                    }
                    .buttonStyle(.plain)
                }
                #endif
            }
            .padding(.horizontal, 20)
        }
    }

    private var ambientView: some View {
        ZStack {
            WatchPalette.background.ignoresSafeArea()
            if state.target > 0 { progressArc(progress: progress, dimmed: true) }
            VStack(spacing: 3) {
                Text(state.zikrLabel)
                    .font(.system(size: 12))
                    .foregroundColor(WatchPalette.textSecondary)
                Text("\(state.count)")
                    .font(.system(size: 50, weight: .bold, design: .rounded))
                    .monospacedDigit()
                    .foregroundColor(WatchPalette.textPrimary)
                if state.target > 0 {
                    cycleDots(total: state.steps.count, completed: state.completedCycles)
                    Text("Total \(state.totalCount)")
                        .font(.system(size: 10))
                        .foregroundColor(WatchPalette.textSecondary)
                }
            }
        }
    }

    private func progressArc(progress: CGFloat, dimmed: Bool) -> some View {
        Circle()
            .trim(from: 0, to: 0.78 * min(max(progress, 0), 1))
            .stroke(
                dimmed ? Color(red: 0x4B/255, green: 0x6B/255, blue: 0x61/255) : WatchPalette.primary,
                style: StrokeStyle(lineWidth: 4.5, lineCap: .round)
            )
            .rotationEffect(.degrees(-230))
            .padding(6)
    }

    private func cycleDots(total: Int, completed: Int) -> some View {
        let safeTotal = min(max(total, 1), 6)
        return HStack(spacing: 8) {
            ForEach(0..<safeTotal, id: \.self) { idx in
                let isDone = idx < completed
                let isCurrent = idx == completed
                Circle()
                    .fill(isDone ? WatchPalette.primary : (isCurrent ? WatchPalette.surfaceActive : WatchPalette.surfaceMuted))
                    .overlay(Circle().stroke(isDone ? WatchPalette.primarySoft : (isCurrent ? WatchPalette.gold : WatchPalette.borderSubtle), lineWidth: 1.5))
                    .frame(width: isCurrent ? 11 : 9, height: isCurrent ? 11 : 9)
            }
        }
    }

    private func circleButton(systemName: String, bg: Color, fg: Color, border: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(fg)
                .frame(width: 34, height: 34)
                .background(bg)
                .clipShape(Circle())
                .overlay(Circle().stroke(border, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}
