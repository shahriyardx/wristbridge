import PhotosUI
import SwiftUI

struct FilesTab: View {
    @Environment(FileTransfers.self) private var files
    @Environment(WatchLink.self) private var link
    @Environment(AppSettings.self) private var settings
    @State private var picked: PhotosPickerItem?
    @State private var pendingVideo: PhotosPickerItem?
    @State private var toDelete: WatchFile?

    var body: some View {
        @Bindable var files = files
        NavigationStack {
            List {
                AppHeader(caption: files.items.isEmpty ? "On your watch" : "\(files.items.count) on your watch", title: "Files") {
                    PhotosPicker(selection: $picked, matching: .any(of: [.images, .videos])) {
                        HeaderButton { Image(systemName: "plus") }
                    }
                    .disabled(link.state != .ready)
                    .accessibilityLabel("Send to watch")
                }
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                    .listRowInsets(EdgeInsets(top: 0, leading: 20, bottom: 8, trailing: 20))
                if files.items.isEmpty && !files.loading {
                    ContentUnavailableView("No files yet", systemImage: "folder",
                                           description: Text(link.state == .ready ? "Send photos from your iPhone with +." : "Connect your watch to see its files."))
                        .listRowBackground(Color.clear)
                }
                ForEach(files.items) { file in
                    HStack(spacing: 14) {
                        Image(systemName: file.symbol)
                            .font(.title3)
                            .frame(width: 44, height: 44)
                            .glassEffect(.regular.tint(file.isMedia ? Color.lavender.opacity(0.35) : Color.mint.opacity(0.3)), in: .rect(cornerRadius: 14))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(file.name).lineLimit(1)
                            Text("\(ByteCountFormatter.string(fromByteCount: file.size, countStyle: .file)) · \(Date(timeIntervalSince1970: Double(file.date) / 1000).formatted(date: .abbreviated, time: .omitted))")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    .contextMenu {
                        Button("Save to iPhone", systemImage: "square.and.arrow.down") { files.save(file) }
                        Button("Delete from watch", systemImage: "trash", role: .destructive) { toDelete = file }
                    }
                    .swipeActions {
                        Button("Delete", systemImage: "trash", role: .destructive) { toDelete = file }
                        Button("Save", systemImage: "square.and.arrow.down") { files.save(file) }.tint(.mint)
                    }
                }
            }
            .refreshable { await files.refresh() }
            .appHeaderNavigation(title: "Files")
            .safeAreaInset(edge: .bottom) {
                if let activity = files.activity {
                    HStack(spacing: 12) {
                        ProgressView(value: files.progress ?? 0).tint(.peach)
                        Text(activity).font(.footnote).lineLimit(1)
                        Button("Cancel", systemImage: "xmark") { files.cancel() }.labelStyle(.iconOnly)
                    }
                    .padding(16)
                    .glassEffect(.regular, in: .capsule)
                    .padding()
                }
            }
            .task(id: link.state) { if link.state == .ready { await files.refresh() } }
            .onChange(of: picked) { _, item in
                guard let item else { return }
                picked = nil
                if settings.warnBeforeVideo, item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) }) { pendingVideo = item } else { files.send(item) }
            }
            .alert("Send video?", isPresented: .constant(pendingVideo != nil), presenting: pendingVideo) { item in
                Button("Send") { files.send(item); pendingVideo = nil }
                Button("Cancel", role: .cancel) { pendingVideo = nil }
            } message: { _ in
                Text("Videos go over Bluetooth at about 100 KB/s, so a 1-minute clip can take several minutes.")
            }
            .confirmationDialog("Delete from watch?", isPresented: .constant(toDelete != nil), presenting: toDelete) { file in
                Button("Delete \(file.name)", role: .destructive) { files.delete(file); toDelete = nil }
                Button("Cancel", role: .cancel) { toDelete = nil }
            }
            .alert(files.message ?? "", isPresented: .constant(files.message != nil)) {
                Button("OK") { files.message = nil }
            }
        }
    }
}
