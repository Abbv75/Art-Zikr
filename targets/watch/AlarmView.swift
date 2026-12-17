import SwiftUI

struct AlarmView: View {
    let prayerName: String
    let onDismiss: () -> Void

    var body: some View {
        VStack(spacing: 10) {
            Image(systemName: "alarm.waves.left.and.right.fill")
                .font(.system(size: 28))
                .foregroundColor(WatchPalette.gold)
            Text("Réveil \(prayerName)")
                .font(.system(size: 17, weight: .bold))
                .foregroundColor(WatchPalette.textPrimary)
            Text("Il est l'heure de se lever pour la prière.")
                .font(.system(size: 11))
                .multilineTextAlignment(.center)
                .foregroundColor(WatchPalette.textSecondary)
            Button(action: onDismiss) {
                Text("Je suis réveillé")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(WatchPalette.background)
                    .frame(maxWidth: .infinity)
                    .frame(height: 36)
                    .background(WatchPalette.primary)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
            .primaryDoubleTapShortcut()
        }
        .padding(.horizontal, 16)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(WatchPalette.background)
    }
}
