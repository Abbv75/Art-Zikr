import SwiftUI

struct ZikrSettingsView: View {
    let state: ActiveZikrState
    let onToggleSensor: () -> Void
    let onSensitivityChanged: (Int) -> Void
    let onResetTestCounter: () -> Void
    let onBackToCounter: () -> Void
    let onOpenPrayers: () -> Void
    #if targetEnvironment(simulator)
    let onSimulateSensorTap: () -> Void
    #endif

    @State private var flashTest = false

    var body: some View {
        VStack(spacing: 7) {
            Button(action: onToggleSensor) {
                HStack {
                    Text("Tap du doigt")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(WatchPalette.textPrimary)
                    Spacer()
                    Text(state.sensorEnabled ? "ON" : "OFF")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(state.sensorEnabled ? WatchPalette.primarySoft : WatchPalette.gold)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(state.sensorEnabled ? WatchPalette.surfaceActive : WatchPalette.surface)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(state.sensorEnabled ? WatchPalette.primary.opacity(0.45) : WatchPalette.borderSubtle, lineWidth: 1)
                )
            }
            .buttonStyle(.plain)

            // Slider continu 1%..100%
            VStack(spacing: 4) {
                HStack {
                    Text("Sensibilité · \(TapSensitivity.label(for: state.sensitivity))")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(WatchPalette.textPrimary)
                    Spacer()
                    Text("\(state.sensitivity)%")
                        .font(.system(size: 11, weight: .bold))
                        .monospacedDigit()
                        .foregroundColor(WatchPalette.gold)
                }

                Slider(
                    value: Binding(
                        get: { Double(state.sensitivity) },
                        set: { onSensitivityChanged(Int($0.rounded())) }
                    ),
                    in: Double(TapSensitivity.min)...Double(TapSensitivity.max),
                    step: 1
                )
                .tint(WatchPalette.primary)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(WatchPalette.surface)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(WatchPalette.borderSubtle, lineWidth: 1))

            // Zone de test en direct sans toucher au vrai cycle Zikiri
            Button(action: onResetTestCounter) {
                HStack {
                    Text(
                        !state.sensorEnabled
                            ? "Capteur désactivé"
                            : (flashTest ? "Tap détecté !" : "Test · Tapez des doigts")
                    )
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(
                        !state.sensorEnabled
                            ? WatchPalette.textSecondary
                            : (flashTest ? WatchPalette.primarySoft : WatchPalette.textPrimary)
                    )
                    Spacer()
                    Text(state.sensorEnabled ? "\(state.testTapCount)" : "--")
                        .font(.system(size: 12, weight: .bold))
                        .monospacedDigit()
                        .foregroundColor(flashTest ? WatchPalette.primarySoft : WatchPalette.gold)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    !state.sensorEnabled
                        ? WatchPalette.surface
                        : (flashTest ? WatchPalette.primary.opacity(0.24) : WatchPalette.surfaceActive)
                )
                .clipShape(RoundedRectangle(cornerRadius: 11))
                .overlay(
                    RoundedRectangle(cornerRadius: 11)
                        .stroke(
                            !state.sensorEnabled
                                ? WatchPalette.borderSubtle
                                : (flashTest ? WatchPalette.primarySoft : WatchPalette.primary.opacity(0.35)),
                            lineWidth: 1
                        )
                )
            }
            .buttonStyle(.plain)

            HStack(spacing: 8) {
                Button(action: onBackToCounter) {
                    Text("Compteur")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(WatchPalette.textPrimary)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(WatchPalette.surface)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(WatchPalette.borderSubtle, lineWidth: 1))
                }
                .buttonStyle(.plain)

                Button(action: onOpenPrayers) {
                    Text("Prières")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(WatchPalette.textSecondary)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(WatchPalette.surface)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(WatchPalette.borderSubtle, lineWidth: 1))
                }
                .buttonStyle(.plain)

                #if targetEnvironment(simulator)
                Button(action: onSimulateSensorTap) {
                    Text("Sim tap")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(WatchPalette.background)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(WatchPalette.gold)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                #endif
            }
        }
        .padding(.horizontal, 10)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(WatchPalette.background)
        .onChange(of: state.lastTestTapAt) { _, newValue in
            guard newValue > 0 else { return }
            flashTest = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.65) {
                flashTest = false
            }
        }
    }
}
