import SwiftUI

/// The watch app's palette, used as accents around Liquid Glass.
extension Color {
    // Data colours, like Apple Health: strong system colours that read well in light and dark mode.
    static let steps = Color.orange
    static let heart = Color.red
    static let distance = Color.teal
    static let floors = Color.purple

    /// Grouped page background and the solid card on top of it (Liquid Glass stays on controls only).
    static let pageBackground = Color(.systemGroupedBackground)
    static let card = Color(.secondarySystemGroupedBackground)

    static let lavender = Color(red: 0xD0 / 255, green: 0xBC / 255, blue: 0xFF / 255)
    static let peach = Color(red: 0xFF / 255, green: 0xB5 / 255, blue: 0x9B / 255)
    static let mint = Color(red: 0x9C / 255, green: 0xF2 / 255, blue: 0xC8 / 255)
    /// Discord "blurple" (#5865F2), the default accent.
    static let blurple = Color(red: 0x58 / 255, green: 0x65 / 255, blue: 0xF2 / 255)
}

extension View {
    /// A solid content card on the grouped background.
    func card(radius: CGFloat = 20) -> some View {
        background(Color.card, in: .rect(cornerRadius: radius, style: .continuous))
    }
}
