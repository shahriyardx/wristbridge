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
            ScrollView {
                LazyVStack(spacing: 12) {
                    AppHeader(caption: files.items.isEmpty ? nil : "\(files.items.count) on your watch", title: "Files") {
                        PhotosPicker(selection: $picked, matching: .any(of: [.images, .videos])) {
                            HeaderButton { Image(systemName: "plus") }
                        }
                        .disabled(link.state != .ready)
                        .accessibilityLabel("Send to watch")
                    }
                    if files.items.isEmpty {
                        emptyCard
                    }
                    ForEach(files.items) { file in
                        FileRow(file: file, onSave: { files.save(file) }, onDelete: { toDelete = file })
                    }
                }
                .padding(.horizontal)
                .padding(.bottom, 24)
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

    private var emptyCard: some View {
        VStack(spacing: 12) {
            Image(systemName: files.loading ? "arrow.triangle.2.circlepath" : "folder")
                .font(.system(size: 40, weight: .semibold))
                .foregroundStyle(Color.lavender)
                .symbolEffect(.rotate, isActive: files.loading)
            Text(files.loading ? "Loading watch files…" : "No files yet").font(.title3.bold())
            Text(link.state == .ready ? "Tap + to send photos or videos to your watch." : "Connect your watch to see its files.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 36)
        .padding(.horizontal, 20)
        .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }
}

private struct FileRow: View {
    let file: WatchFile
    let onSave: () -> Void
    let onDelete: () -> Void

    var body: some View {
        HStack(spacing: 14) {
            Image(systemName: file.symbol)
                .font(.title3)
                .frame(width: 46, height: 46)
                .background((file.isMedia ? Color.lavender : Color.mint).opacity(0.25), in: .rect(cornerRadius: 14))
            VStack(alignment: .leading, spacing: 2) {
                Text(file.name).font(.body.weight(.medium)).lineLimit(1)
                Text("\(ByteCountFormatter.string(fromByteCount: file.size, countStyle: .file)) · \(Date(timeIntervalSince1970: Double(file.date) / 1000).formatted(date: .abbreviated, time: .omitted))")
                    .font(.caption).foregroundStyle(.secondary)
            }
            Spacer(minLength: 8)
            Menu {
                Button("Save to iPhone", systemImage: "square.and.arrow.down", action: onSave)
                Button("Delete from watch", systemImage: "trash", role: .destructive, action: onDelete)
            } label: {
                Image(systemName: "ellipsis")
                    .font(.body.weight(.semibold))
                    .frame(width: 36, height: 36)
                    .contentShape(.circle)
            }
            .accessibilityLabel("Actions for \(file.name)")
        }
        .padding(14)
        .glassEffect(.regular, in: .rect(cornerRadius: 22))
        .contextMenu {
            Button("Save to iPhone", systemImage: "square.and.arrow.down", action: onSave)
            Button("Delete from watch", systemImage: "trash", role: .destructive, action: onDelete)
        }
    }
}
