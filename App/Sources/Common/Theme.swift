import SwiftUI

enum Theme {
    static let accent = Color("AccentColor")

    static func color(for highlight: HighlightColor) -> Color {
        switch highlight {
        case .yellow: Color(red: 1.0, green: 0.80, blue: 0.10)
        case .green: Color(red: 0.30, green: 0.80, blue: 0.45)
        case .blue: Color(red: 0.30, green: 0.62, blue: 1.0)
        case .pink: Color(red: 1.0, green: 0.42, blue: 0.62)
        }
    }
}

/// Karte mit weichem Hintergrund, für Übersichten.
struct Card<Content: View>: View {
    var content: Content
    init(@ViewBuilder content: () -> Content) { self.content = content() }

    var body: some View {
        content
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }
}

/// Zitat aus dem Buch mit Farbbalken.
struct QuoteView: View {
    var text: String
    var color: HighlightColor
    var lineLimit: Int? = nil

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            RoundedRectangle(cornerRadius: 2)
                .fill(Theme.color(for: color))
                .frame(width: 4)
            Text(text)
                .font(.system(.body, design: .serif))
                .lineLimit(lineLimit)
                .foregroundStyle(.primary)
        }
        .fixedSize(horizontal: false, vertical: true)
    }
}
