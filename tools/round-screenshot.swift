// Turns a square watch screenshot into a round "watch face" PNG with a thin bezel and a transparent background.
// With "phone" as a third argument, rounds an iPhone screenshot's corners instead.
// Run: swift tools/round-screenshot.swift <in.png> <out.png> [phone]
import AppKit

let args = CommandLine.arguments
let shot = NSImage(contentsOfFile: args[1])!
if args.count > 3, args[3] == "phone" {
    let w = 600.0, h = w * shot.size.height / shot.size.width
    let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(w), pixelsHigh: Int(h), bitsPerSample: 8, samplesPerPixel: 4,
                               hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
    NSBezierPath(roundedRect: NSRect(x: 0, y: 0, width: w, height: h), xRadius: w * 0.13, yRadius: w * 0.13).addClip()
    shot.draw(in: NSRect(x: 0, y: 0, width: w, height: h))
    NSGraphicsContext.restoreGraphicsState()
    try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: args[2]))
    print("wrote \(args[2])")
    exit(0)
}
let size = 520.0, bezel = 16.0
let canvas = NSRect(x: 0, y: 0, width: size, height: size)
let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(size), pixelsHigh: Int(size), bitsPerSample: 8,
                           samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
NSGraphicsContext.saveGraphicsState()
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
NSColor(red: 0.16, green: 0.16, blue: 0.18, alpha: 1).setFill()
NSBezierPath(ovalIn: canvas).fill()
let face = canvas.insetBy(dx: bezel, dy: bezel)
NSBezierPath(ovalIn: face).addClip()
shot.draw(in: face)
NSGraphicsContext.restoreGraphicsState()
try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: args[2]))
print("wrote \(args[2])")
