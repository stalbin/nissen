import SwiftUI

/// Termometern när barnen letar efter dockan: blått längst ner, eldrött högst upp.
/// warmth 0 = iskallt, 1 = dockan är alldeles här.
struct ThermometerView: View {
    let warmth: Double

    private static let cold = Color(red: 0.12, green: 0.44, blue: 0.85)
    private static let mid = Color(red: 0.96, green: 0.77, blue: 0)
    private static let hot = Color(red: 0.88, green: 0.11, blue: 0.11)

    /// Färgen på en viss höjd, för kulan längst ner.
    private var bulbColor: Color {
        let f = warmth
        func mix(_ a: Color, _ b: Color, _ t: Double) -> Color {
            let x = UIColor(a), y = UIColor(b)
            var r1: CGFloat = 0, g1: CGFloat = 0, b1: CGFloat = 0, a1: CGFloat = 0
            var r2: CGFloat = 0, g2: CGFloat = 0, b2: CGFloat = 0, a2: CGFloat = 0
            x.getRed(&r1, green: &g1, blue: &b1, alpha: &a1); y.getRed(&r2, green: &g2, blue: &b2, alpha: &a2)
            return Color(red: r1 + (r2 - r1) * t, green: g1 + (g2 - g1) * t, blue: b1 + (b2 - b1) * t)
        }
        return f < 0.5 ? mix(Self.cold, Self.mid, f * 2) : mix(Self.mid, Self.hot, (f - 0.5) * 2)
    }

    var body: some View {
        let tube: CGFloat = 16, bulb: CGFloat = 38, height: CGFloat = 150
        ZStack(alignment: .bottom) {
            // Glaset
            Capsule().fill(.white.opacity(0.92)).frame(width: tube, height: height)
                .overlay(Capsule().stroke(.black.opacity(0.4), lineWidth: 1.5))
                .padding(.bottom, bulb / 2)
            // Vätskan med färgskalan, upp till nivån
            LinearGradient(colors: [Self.hot, Self.mid, Self.cold], startPoint: .top, endPoint: .bottom)
                .frame(width: tube - 7, height: height - 6)
                .mask(alignment: .bottom) {
                    Capsule().frame(width: tube - 7, height: max(tube - 7, (height - 6) * warmth))
                }
                .padding(.bottom, bulb / 2 + 3)
            Circle().fill(.white.opacity(0.92)).frame(width: bulb, height: bulb)
                .overlay(Circle().stroke(.black.opacity(0.4), lineWidth: 1.5))
            Circle().fill(bulbColor).frame(width: bulb - 8, height: bulb - 8).padding(.bottom, 4)
        }
        .frame(width: 44)
        .animation(.easeInOut(duration: 0.7), value: warmth)
        .allowsHitTesting(false)
    }
}
