import SwiftUI
import WidgetKit

/// Tafakkur "Sukut" (moonlit) dark tokens + shared widget shapes, ported from the
/// design system. Presentation only: every value shown still comes from the shared snapshot.
enum SurfaceDesign {
    static let fg = Color(red: 0.957, green: 0.965, blue: 0.984)
    static let fg2 = Color(red: 0.882, green: 0.902, blue: 0.961).opacity(0.64)
    static let fg3 = Color(red: 0.882, green: 0.902, blue: 0.961).opacity(0.36)
    static let track = Color(red: 0.588, green: 0.627, blue: 0.784).opacity(0.18)
    static let sep = Color(red: 0.588, green: 0.627, blue: 0.784).opacity(0.16)
    static let cardTop = Color(red: 0.102, green: 0.125, blue: 0.196)
    static let cardBottom = Color(red: 0.078, green: 0.094, blue: 0.149)
    static let bg2 = Color(red: 0.137, green: 0.165, blue: 0.239)

    static var cardBackground: LinearGradient {
        LinearGradient(colors: [cardTop, cardBottom], startPoint: .top, endPoint: .bottom)
    }

    static func accent(_ kind: SurfaceKind) -> Color {
        switch kind {
        case .today, .balance: return Color(red: 0.541, green: 0.627, blue: 0.910) // teal #8AA0E8
        case .prayer, .quran: return Color(red: 0.902, green: 0.800, blue: 0.627)  // gold #E6CCA0
        case .habits: return Color(red: 0.525, green: 0.773, blue: 0.847)          // sky #86C5D8
        case .dhikr: return Color(red: 0.624, green: 0.816, blue: 0.690)           // green #9FD0B0
        case .reviews, .learning: return Color(red: 0.725, green: 0.541, blue: 0.878) // purple #B98AE0
        case .journal: return Color(red: 0.878, green: 0.541, blue: 0.659)         // rose #E08AA8
        case .finance: return Color(red: 0.878, green: 0.725, blue: 0.541)         // warn #E0B98A
        }
    }

    /// Accent for a Live Activity / session kind (string keys from the shared snapshot).
    static func sessionAccent(_ kind: String) -> Color {
        switch kind {
        case "focus": return accent(.today)
        case "break": return accent(.habits)
        case "prayer": return accent(.prayer)
        case "dhikr", "adhkar": return accent(.dhikr)
        case "review": return accent(.reviews)
        default: return .accentColor
        }
    }

    /// Per-dimension dot colors for the balance radar, keyed by the snapshot's balance keys.
    static func balanceColor(_ key: String) -> Color {
        switch key {
        case "spiritual": return Color(red: 0.902, green: 0.882, blue: 0.839)
        case "physical": return Color(red: 0.659, green: 0.765, blue: 0.416)
        case "emotional": return Color(red: 0.878, green: 0.541, blue: 0.659)
        case "social": return Color(red: 0.298, green: 0.761, blue: 1.0)
        case "financial": return Color(red: 0.788, green: 0.635, blue: 0.306)
        case "educational": return Color(red: 0.655, green: 0.545, blue: 0.980)
        case "productivity": return Color(red: 0.541, green: 0.627, blue: 0.910)
        default: return accent(.balance)
        }
    }
}

extension SurfaceItem {
    /// A 0...1 meter value parsed from a recorded percentage subtitle (e.g. "84%").
    /// Returns nil for untracked dimensions, so the UI shows an empty, not an invented, value.
    var meterValue: Double? {
        guard subtitle.contains("%") else { return nil }
        let digits = subtitle.prefix { $0.isNumber || $0 == "٠" }
        guard let n = Int(String(digits).compactMap { $0.wholeNumberValue }.reduce(into: "") { $0 += String($1) }) else { return nil }
        return min(1, max(0, Double(n) / 100))
    }
}

/// Rounded progress bar (design WBar, iOS capsule variant).
struct SurfaceBar: View {
    let progress: Double
    var color: Color
    var height: CGFloat = 5
    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(SurfaceDesign.track)
                Capsule().fill(color)
                    .frame(width: max(0, min(1, progress)) * geo.size.width)
            }
        }
        .frame(height: height)
    }
}

/// Progress ring with a centered label (design WRing).
struct SurfaceRing<Label: View>: View {
    let progress: Double
    var color: Color
    var lineWidth: CGFloat = 6
    @ViewBuilder var label: () -> Label
    var body: some View {
        ZStack {
            Circle().stroke(SurfaceDesign.track, lineWidth: lineWidth)
            Circle()
                .trim(from: 0, to: max(0, min(1, progress)))
                .stroke(color, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
            label()
        }
    }
}

/// One header row: accent glyph + title, optional trailing text (design WHead).
struct SurfaceHeader: View {
    let title: String
    let systemImage: String
    let accent: Color
    var trailing: String? = nil
    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: systemImage).font(.caption2.weight(.bold)).foregroundStyle(accent)
            Text(title).font(.caption.weight(.semibold)).foregroundStyle(accent).lineLimit(1)
            Spacer(minLength: 0)
            if let trailing { Text(trailing).font(.caption2).foregroundStyle(SurfaceDesign.fg2).lineLimit(1) }
        }
    }
}

/// Six-dimension hexagon radar (design Radar). Untracked dimensions collapse to the center.
struct SurfaceRadar: View {
    let values: [Double]
    let dotColors: [Color]
    let accent: Color
    var showDots: Bool = true

    private func point(_ i: Int, _ v: Double, _ c: CGPoint, _ r: CGFloat) -> CGPoint {
        let a = -Double.pi / 2 + Double(i) * Double.pi / 3
        return CGPoint(x: c.x + CGFloat(cos(a)) * r * CGFloat(v), y: c.y + CGFloat(sin(a)) * r * CGFloat(v))
    }
    private func ring(_ f: Double, _ c: CGPoint, _ r: CGFloat) -> Path {
        Path { p in
            for i in values.indices {
                let pt = point(i, f, c, r)
                if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
            }
            p.closeSubpath()
        }
    }
    var body: some View {
        GeometryReader { geo in
            let size = min(geo.size.width, geo.size.height)
            let c = CGPoint(x: geo.size.width / 2, y: geo.size.height / 2)
            let r = size / 2 - 2
            ZStack {
                ForEach([1.0 / 3, 2.0 / 3, 1.0], id: \.self) { f in
                    ring(f, c, r).stroke(SurfaceDesign.track, lineWidth: 1)
                }
                ForEach(values.indices, id: \.self) { i in
                    Path { p in p.move(to: c); p.addLine(to: point(i, 1, c, r)) }
                        .stroke(SurfaceDesign.track, lineWidth: 1)
                }
                ring(values.isEmpty ? 0 : 1, c, r).opacity(0) // keep bounds stable
                valuePath(c, r).fill(accent.opacity(0.28))
                valuePath(c, r).stroke(accent, lineWidth: 1.6)
                if showDots {
                    ForEach(values.indices, id: \.self) { i in
                        Circle().fill(dotColors[i])
                            .frame(width: 5, height: 5)
                            .position(point(i, values[i], c, r))
                    }
                }
            }
        }
    }
    private func valuePath(_ c: CGPoint, _ r: CGFloat) -> Path {
        Path { p in
            for (i, v) in values.enumerated() {
                let pt = point(i, v, c, r)
                if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
            }
            p.closeSubpath()
        }
    }
}
