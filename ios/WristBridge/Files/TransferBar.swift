import SwiftUI

/// Floating bar for the running file transfer: what, how much, how fast, how long, and what's queued.
struct TransferBar: View {
    @Environment(FileTransfers.self) private var files
    @Environment(AppSettings.self) private var settings

    var body: some View {
        if let title = files.jobs.current {
            let transfer = files.jobs.transfer
            HStack(spacing: 12) {
                Image(systemName: transfer.map { $0.upload ? "arrow.up" : "arrow.down" } ?? "hourglass")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 34, height: 34)
                    .background(settings.accentColor, in: .circle)
                VStack(alignment: .leading, spacing: 5) {
                    HStack {
                        Text(transfer.map { ($0.upload ? "Sending " : "Saving ") + $0.name } ?? title)
                            .font(.subheadline.weight(.semibold))
                            .lineLimit(1)
                            .truncationMode(.middle)
                        Spacer(minLength: 4)
                        if files.jobs.waiting > 0 {
                            Text("+\(files.jobs.waiting) waiting").font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    ProgressView(value: transfer?.fraction ?? 0)
                        .tint(settings.accentColor)
                    Text(transfer?.detail ?? "Preparing…")
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                Button { files.cancel() } label: {
                    Image(systemName: "xmark").font(.system(size: 13, weight: .bold)).frame(width: 30, height: 30)
                }
                .buttonStyle(.plain)
                .glassEffect(.regular.interactive(), in: .circle)
                .accessibilityLabel("Cancel transfer")
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .glassEffect(.regular, in: .rect(cornerRadius: 22, style: .continuous))
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
            .animation(.easeInOut(duration: 0.2), value: transfer?.done)
        }
    }
}
