// Turns a square watch screenshot into a round "watch face" PNG with a thin bezel and a transparent background.
// Run: swift tools/round-screenshot.swift <in.png> <out.png>
import AppKit

let args = CommandLine.arguments
let shot = NSImage(contentsOfFile: args[1])!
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
