// Turns the rounded logo artwork into a full-bleed square app icon: crops to the artwork,
// and fills the baked-in black corners with a matching gradient (iOS/Wear OS apply their own masks).
// Run: swift tools/make-icon.swift docs/assets/logo-source.png <out.png> <size> [full|background|wave]
//   full: the square icon (iPhone). background / wave: Wear OS adaptive-icon layers (the wave sits in the 66% safe zone).
import AppKit
import CoreImage

let args = CommandLine.arguments
let input = NSImage(contentsOfFile: args[1])!
let outPath = args[2]
let size = Int(args.count > 3 ? args[3] : "1024")!
let mode = args.count > 4 ? args[4] : "full"
let source = CIImage(cgImage: input.cgImage(forProposedRect: nil, context: nil, hints: nil)!)

// Bounding box of the non-black artwork.
let rep = NSBitmapImageRep(ciImage: source)
var minX = rep.pixelsWide, minY = rep.pixelsHigh, maxX = 0, maxY = 0
for y in stride(from: 0, to: rep.pixelsHigh, by: 2) {
    for x in stride(from: 0, to: rep.pixelsWide, by: 2) {
        guard let c = rep.colorAt(x: x, y: y)?.usingColorSpace(.sRGB) else { continue }
        if c.redComponent + c.greenComponent + c.blueComponent > 0.45 {
            minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y)
        }
    }
}
let side = max(maxX - minX, maxY - minY)
// NSBitmapImageRep rows run top-down; Core Image is bottom-up.
let crop = CGRect(x: minX, y: rep.pixelsHigh - minY - side, width: side, height: side)
let scale = CGFloat(size) / CGFloat(side)
let art = source.cropped(to: crop)
    .transformed(by: CGAffineTransform(translationX: -crop.minX, y: -crop.minY).concatenating(CGAffineTransform(scaleX: scale, y: scale)))

// Background: a diagonal gradient from colours sampled inside the artwork's top-left and bottom-right.
func sample(_ fx: Double, _ fy: Double) -> CIColor {
    let x = minX + Int(Double(side) * fx), y = minY + Int(Double(side) * fy)
    let c = rep.colorAt(x: x, y: y)!.usingColorSpace(.sRGB)!
    return CIColor(red: c.redComponent, green: c.greenComponent, blue: c.blueComponent)
}
let background = CIFilter(name: "CILinearGradient", parameters: [
    "inputPoint0": CIVector(x: 0, y: CGFloat(size)), "inputColor0": sample(0.12, 0.12),
    "inputPoint1": CIVector(x: CGFloat(size), y: 0), "inputColor1": sample(0.88, 0.88),
])!.outputImage!.cropped(to: CGRect(x: 0, y: 0, width: size, height: size))

// Mask: keep the artwork where it isn't the black surround (soft edge to avoid a dark fringe).
let mask = art.applyingFilter("CIColorMatrix", parameters: [
    // Any non-black pixel becomes fully opaque; only the near-black surround (and its thin edge) is replaced.
    "inputRVector": CIVector(x: 6, y: 6, z: 6, w: 0),
    "inputGVector": CIVector(x: 6, y: 6, z: 6, w: 0),
    "inputBVector": CIVector(x: 6, y: 6, z: 6, w: 0),
    "inputAVector": CIVector(x: 0, y: 0, z: 0, w: 1),
    "inputBiasVector": CIVector(x: -0.6, y: -0.6, z: -0.6, w: 0),
]).applyingFilter("CIColorClamp")
let full = CGRect(x: 0, y: 0, width: size, height: size)
let composed: CIImage
switch mode {
case "background":
    composed = background
case "wave":
    // Only the white wave (bright, low-saturation pixels), shrunk into the adaptive icon's safe zone.
    let white = art.applyingFilter("CIColorMatrix", parameters: [
        "inputRVector": CIVector(x: 0, y: 0, z: 0, w: 0), "inputGVector": CIVector(x: 0, y: 0, z: 0, w: 0),
        "inputBVector": CIVector(x: 0, y: 0, z: 0, w: 0),
        // alpha from red: the wave is white, the gradient has little red at the same brightness.
        "inputAVector": CIVector(x: 8, y: 0, z: 0, w: 0), "inputBiasVector": CIVector(x: 1, y: 1, z: 1, w: -6.4),
    ]).applyingFilter("CIColorClamp")
    let k = 0.62, offset = CGFloat(size) * (1 - k) / 2
    composed = white.transformed(by: CGAffineTransform(scaleX: k, y: k).concatenating(CGAffineTransform(translationX: offset, y: offset)))
        .composited(over: CIImage(color: .clear).cropped(to: full))
default:
    composed = art.applyingFilter("CIBlendWithMask", parameters: ["inputBackgroundImage": background, "inputMaskImage": mask])
}
let output = composed.cropped(to: full)

let context = CIContext()
let cg = context.createCGImage(output, from: full)!
let png = NSBitmapImageRep(cgImage: cg).representation(using: .png, properties: [:])!
try! png.write(to: URL(fileURLWithPath: outPath))
print("wrote \(outPath) (\(size)px, artwork \(side)px at \(minX),\(minY))")
