import SwiftUI

/// Obsidienne / Sauge / Champagne palette matching Android `PrayerWatchTheme.kt` and mobile tokens.
enum WatchPalette {
    static let background = Color(red: 0x07 / 255, green: 0x0A / 255, blue: 0x09 / 255)
    static let surface = Color(red: 0x10 / 255, green: 0x15 / 255, blue: 0x13 / 255)
    static let surfaceMuted = Color(red: 0x18 / 255, green: 0x20 / 255, blue: 0x1D / 255)
    static let surfaceActive = Color(red: 0x10 / 255, green: 0x2A / 255, blue: 0x22 / 255)

    static let primary = Color(red: 0x5C / 255, green: 0xC4 / 255, blue: 0x9A / 255)
    static let primarySoft = Color(red: 0x86 / 255, green: 0xDF / 255, blue: 0xB9 / 255)
    static let gold = Color(red: 0xDF / 255, green: 0xC5 / 255, blue: 0x8E / 255)

    static let textPrimary = Color(red: 0xF4 / 255, green: 0xF1 / 255, blue: 0xEA / 255)
    static let textSecondary = Color(red: 0x9E / 255, green: 0xA8 / 255, blue: 0xA4 / 255)
    static let borderSubtle = Color.white.opacity(0.09)
    static let dangerText = Color(red: 0xFC / 255, green: 0xA5 / 255, blue: 0xA5 / 255)
    static let dangerSurface = Color(red: 0x2B / 255, green: 0x14 / 255, blue: 0x17 / 255)
}

extension View {
    @ViewBuilder
    func primaryDoubleTapShortcut() -> some View {
        if #available(watchOS 11.0, *) {
            self.handGestureShortcut(.primaryAction)
        } else {
            self
        }
    }
}
