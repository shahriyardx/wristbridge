// Renders the README banner (1280x640): logo, name, tagline and a round watch screenshot on a blurple gradient.
// Run: swift tools/make-banner.swift docs/assets/banner.png [square-watch-screenshot.png]
import AppKit

let out = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "banner.png"
let W = 1280.0, H = 640.0
let image = NSImage(size: NSSize(width: W, height: H))
image.lockFocus()

let gradient = NSGradient(colors: [NSColor(red: 0.48, green: 0.53, blue: 1.0, alpha: 1), NSColor(red: 0.20, green: 0.24, blue: 0.80, alpha: 1)])!
gradient.draw(in: NSRect(x: 0, y: 0, width: W, height: H), angle: -35)

// Soft light blob behind the watch.
NSColor(white: 1, alpha: 0.10).setFill()
NSBezierPath(ovalIn: NSRect(x: 760, y: 70, width: 500, height: 500)).fill()

// Logo.
if let logo = NSImage(contentsOfFile: "ios/WristBridge/Assets.xcassets/AppIcon.appiconset/AppIcon.png") {
    let rect = NSRect(x: 96, y: 390, width: 120, height: 120)
    NSGraphicsContext.saveGraphicsState()
    NSBezierPath(roundedRect: rect, xRadius: 28, yRadius: 28).addClip()
    logo.draw(in: rect)
    NSGraphicsContext.restoreGraphicsState()
}

func text(_ s: String, _ font: NSFont, _ color: NSColor, at p: NSPoint) {
    (s as NSString).draw(at: p, withAttributes: [.font: font, .foregroundColor: color])
}
text("WristBridge", .systemFont(ofSize: 92, weight: .heavy), .white, at: NSPoint(x: 90, y: 255))
text("Your Galaxy Watch, on your iPhone.", .systemFont(ofSize: 36, weight: .semibold), NSColor(white: 1, alpha: 0.92), at: NSPoint(x: 96, y: 200))

// Feature chips.
var x = 96.0
for chip in ["Notifications", "Calls", "Music", "Health", "Files"] {
    let font = NSFont.systemFont(ofSize: 22, weight: .semibold)
    let width = (chip as NSString).size(withAttributes: [.font: font]).width + 36
    NSColor(white: 1, alpha: 0.18).setFill()
    NSBezierPath(roundedRect: NSRect(x: x, y: 118, width: width, height: 46), xRadius: 23, yRadius: 23).fill()
    text(chip, font, .white, at: NSPoint(x: x + 18, y: 128))
    x += width + 12
}
text("Open source · No iPhone app required for the basics", .systemFont(ofSize: 20, weight: .medium), NSColor(white: 1, alpha: 0.75), at: NSPoint(x: 96, y: 70))

// Round watch with a real screenshot.
let watch = NSRect(x: 820, y: 130, width: 380, height: 380)
NSColor(red: 0.10, green: 0.10, blue: 0.12, alpha: 1).setFill()
NSBezierPath(ovalIn: watch.insetBy(dx: -18, dy: -18)).fill()
if let shot = NSImage(contentsOfFile: CommandLine.arguments.count > 2 ? CommandLine.arguments[2] : "docs/assets/screenshots/watch-home.png") {
    NSGraphicsContext.saveGraphicsState()
    NSBezierPath(ovalIn: watch).addClip()
    shot.draw(in: watch)
    NSGraphicsContext.restoreGraphicsState()
}

image.unlockFocus()
let rep = NSBitmapImageRep(data: image.tiffRepresentation!)!
try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: out))
print("wrote \(out)")
