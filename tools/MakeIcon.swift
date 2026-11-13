import AppKit

// One icon design for every platform, drawn with the same blade geometry as FanArtwork.
//   MakeIcon mac <out.png>  — 1024 px macOS icon: rounded tile on transparent canvas, with shadow
//   MakeIcon ios <out.png>  — 1024 px iOS icon: full-bleed square, no alpha (iOS applies the mask)
@main struct MakeIcon {
    static let gold = CGColor(srgbRed: 0.85, green: 0.72, blue: 0.49, alpha: 1)

    static func blade() -> CGPath {
        let p = CGMutablePath()
        p.move(to: CGPoint(x: -9, y: -10))
        p.addCurve(to: CGPoint(x: -23, y: -114), control1: CGPoint(x: -15, y: -40), control2: CGPoint(x: -34, y: -102))
        p.addQuadCurve(to: CGPoint(x: 11, y: -116), control: CGPoint(x: -4, y: -123))
        p.addCurve(to: CGPoint(x: 13, y: -22), control1: CGPoint(x: 23, y: -84), control2: CGPoint(x: 8, y: -44))
        p.addQuadCurve(to: CGPoint(x: -9, y: -10), control: CGPoint(x: 20, y: 0))
        p.closeSubpath()
        return p
    }

    static func gradient(_ colors: [CGColor], _ locations: [CGFloat]) -> CGGradient {
        CGGradient(colorsSpace: CGColorSpace(name: CGColorSpace.sRGB), colors: colors as CFArray, locations: locations)!
    }

    /// Draws background, glow and fan into `rect` (top-left origin, y down).
    static func drawArtwork(_ c: CGContext, in rect: CGRect, bladeScale: CGFloat) {
        c.saveGState()
        c.drawLinearGradient(gradient([CGColor(srgbRed: 0.15, green: 0.165, blue: 0.175, alpha: 1), CGColor(srgbRed: 0.05, green: 0.058, blue: 0.065, alpha: 1)], [0, 1]),
                             start: CGPoint(x: rect.minX, y: rect.minY), end: CGPoint(x: rect.maxX, y: rect.maxY), options: [])
        let center = CGPoint(x: rect.midX, y: rect.midY)
        c.drawRadialGradient(gradient([gold.copy(alpha: 0.22)!, gold.copy(alpha: 0)!], [0, 1]),
                             startCenter: center, startRadius: 0, endCenter: center, endRadius: rect.width * 0.46, options: [])
        c.translateBy(x: center.x, y: center.y)
        c.scaleBy(x: bladeScale, y: bladeScale)
        let shade = gradient([CGColor(srgbRed: 0.32, green: 0.21, blue: 0.12, alpha: 1), gold, CGColor(srgbRed: 0.53, green: 0.36, blue: 0.20, alpha: 1)], [0, 0.5, 1])
        c.rotate(by: -.pi / 9)
        for _ in 0..<3 {
            c.saveGState()
            c.setShadow(offset: CGSize(width: 0, height: 2), blur: 6, color: CGColor(gray: 0, alpha: 0.45))
            c.addPath(blade()); c.setFillColor(gold); c.fillPath()
            c.restoreGState()
            c.saveGState()
            c.addPath(blade()); c.clip()
            c.drawLinearGradient(shade, start: CGPoint(x: -30, y: -80), end: CGPoint(x: 24, y: -50), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
            c.restoreGState()
            c.rotate(by: 2 * .pi / 3)
        }
        let hub = CGRect(x: -21, y: -21, width: 42, height: 42)
        c.saveGState()
        c.addEllipse(in: hub); c.clip()
        c.drawLinearGradient(gradient([CGColor(gray: 0.24, alpha: 1), CGColor(gray: 0.09, alpha: 1)], [0, 1]), start: CGPoint(x: -21, y: -21), end: CGPoint(x: 21, y: 21), options: [])
        c.restoreGState()
        c.setStrokeColor(gold.copy(alpha: 0.75)!); c.setLineWidth(1.4); c.strokeEllipse(in: hub)
        c.setFillColor(gold); c.fillEllipse(in: CGRect(x: -3.5, y: -3.5, width: 7, height: 7))
        c.restoreGState()
    }

    static func main() throws {
        let args = CommandLine.arguments
        guard args.count == 3, ["mac", "ios"].contains(args[1]) else {
            FileHandle.standardError.write("usage: MakeIcon mac|ios <out.png>\n".data(using: .utf8)!); exit(2)
        }
        let size = 1024
        let ios = args[1] == "ios"
        let c = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0,
                          space: CGColorSpace(name: CGColorSpace.sRGB)!,
                          bitmapInfo: ios ? CGImageAlphaInfo.noneSkipLast.rawValue : CGImageAlphaInfo.premultipliedLast.rawValue)!
        // Flip to a top-left origin so the blade geometry matches the in-app artwork.
        c.translateBy(x: 0, y: CGFloat(size)); c.scaleBy(x: 1, y: -1)
        if ios {
            drawArtwork(c, in: CGRect(x: 0, y: 0, width: size, height: size), bladeScale: 3.05)
        } else {
            // macOS grid: 824 px tile centred on a 1024 canvas, ~185 px corner radius, soft drop shadow.
            let tile = CGRect(x: 100, y: 100, width: 824, height: 824)
            let shape = CGPath(roundedRect: tile, cornerWidth: 185, cornerHeight: 185, transform: nil)
            c.saveGState()
            c.setShadow(offset: CGSize(width: 0, height: -10), blur: 28, color: CGColor(gray: 0, alpha: 0.35))
            c.addPath(shape); c.setFillColor(CGColor(gray: 0.08, alpha: 1)); c.fillPath()
            c.restoreGState()
            c.saveGState()
            c.addPath(shape); c.clip()
            drawArtwork(c, in: tile, bladeScale: 2.5)
            c.restoreGState()
            c.addPath(shape); c.setStrokeColor(CGColor(gray: 1, alpha: 0.08)); c.setLineWidth(2); c.strokePath()
        }
        let rep = NSBitmapImageRep(cgImage: c.makeImage()!)
        try rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: args[2]))
    }
}
