import SwiftUI

/// App Store-style header: small caption, big bold title and a round watch button on the same line.
/// It scrolls with the content; the compact navigation bar only appears once it has scrolled away.
struct AppHeader<Accessory: View>: View {
    let caption: String
    let title: String
    @ViewBuilder var accessory: () -> Accessory
    @Environment(WatchLink.self) private var link
    @State private var showLog = false

    var body: some View {
        HStack(alignment: .bottom) {
            VStack(alignment: .leading, spacing: 2) {
                Text(caption.uppercased())
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.secondary)
                Text(title)
                    .font(.largeTitle.bold())
            }
            Spacer()
            accessory()
            Button { showLog = true } label: {
                ZStack {
                    Circle()
                        .trim(from: 0, to: Double(link.watchBattery ?? 0) / 100)
                        .stroke(link.state == .ready ? Color.mint : .secondary, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    Image(systemName: "applewatch.side.right")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(link.state == .ready ? Color.primary : .secondary)
                }
                .frame(width: 38, height: 38)
                .glassEffect(.regular, in: .circle)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Watch \(link.state.rawValue)")
        }
        .padding(.top, 8)
        .sheet(isPresented: $showLog) {
            NavigationStack {
                List(LinkLog.shared.lines.reversed(), id: \.self) { Text($0).font(.caption.monospaced()) }
                    .navigationTitle("Link log")
                    .navigationBarTitleDisplayMode(.inline)
            }
        }
    }
}

extension AppHeader where Accessory == EmptyView {
    init(caption: String, title: String) {
        self.init(caption: caption, title: title) { EmptyView() }
    }
}

/// A round glass button sized to sit next to the header's watch button.
struct HeaderButton<Label: View>: View {
    @ViewBuilder var label: () -> Label
    var body: some View {
        label()
            .font(.system(size: 17, weight: .semibold))
            .frame(width: 38, height: 38)
            .glassEffect(.regular.interactive(), in: .circle)
    }
}

extension View {
    /// Hides the navigation bar while the in-content header is visible, and shows a compact title after it scrolls away.
    func appHeaderNavigation(title: String) -> some View {
        modifier(AppHeaderNavigation(title: title))
    }
}

private struct AppHeaderNavigation: ViewModifier {
    let title: String
    @State private var scrolledPastHeader = false

    func body(content: Content) -> some View {
        content
            .onScrollGeometryChange(for: Bool.self) { geo in
                geo.contentOffset.y + geo.contentInsets.top > 60
            } action: { _, past in
                withAnimation(.easeInOut(duration: 0.2)) { scrolledPastHeader = past }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbarVisibility(scrolledPastHeader ? .visible : .hidden, for: .navigationBar)
    }
}

extension Date {
    /// "TUESDAY, 16 DECEMBER" style caption, like the App Store's Today tab.
    var headerCaption: String { formatted(.dateTime.weekday(.wide).day().month(.wide)) }
}
