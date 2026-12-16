import SwiftUI

/// App Store-style header: big bold title and a round watch button on the same line.
/// It scrolls with the content; the compact navigation bar only appears once it has scrolled away.
struct AppHeader<Accessory: View>: View {
    let title: String
    @ViewBuilder var accessory: @MainActor () -> Accessory
    @Environment(WatchLink.self) private var link
    @State private var showLog = false

    var body: some View {
        HStack(alignment: .bottom) {
            Text(title)
                .font(.largeTitle.bold())
            Spacer()
            accessory()
            Button { showLog = true } label: {
                ZStack {
                    Circle()
                        .trim(from: 0, to: Double(link.watchBattery ?? 0) / 100)
                        .stroke(link.state == .ready ? Color.green : .secondary, style: StrokeStyle(lineWidth: 3, lineCap: .round))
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
    init(title: String) {
        self.init(title: title) { EmptyView() }
    }
}

/// A round glass button sized to sit next to the header's watch button.
struct HeaderButton<Label: View>: View {
    @ViewBuilder var label: @MainActor () -> Label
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


/// Every tab uses this page so the header and cards sit in exactly the same place.
struct TabPage<Accessory: View, Content: View>: View {
    let title: String
    @ViewBuilder var accessory: @MainActor () -> Accessory
    @ViewBuilder var content: @MainActor () -> Content

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 16) {
                AppHeader(title: title, accessory: accessory)
                content()
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
        .background(Color.pageBackground.ignoresSafeArea())
        .appHeaderNavigation(title: title)
    }
}

extension TabPage where Accessory == EmptyView {
    init(title: String, @ViewBuilder content: @escaping @MainActor () -> Content) {
        self.init(title: title, accessory: { EmptyView() }, content: content)
    }
}

/// A glass card with a coloured section title, used for grouped content and settings.
struct GlassSection<Content: View>: View {
    let title: String
    let symbol: String
    var footer: String? = nil
    @ViewBuilder var content: @MainActor () -> Content
    @Environment(AppSettings.self) private var settings

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 12) {
                Label(title, systemImage: symbol).font(.subheadline.weight(.semibold)).foregroundStyle(settings.accentColor)
                content()
            }
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .card()
            if let footer {
                Text(footer).font(.footnote).foregroundStyle(.secondary).padding(.horizontal, 20)
            }
        }
    }
}
