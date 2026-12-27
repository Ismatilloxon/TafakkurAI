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
        case .prayer, .quran, .ayah: return Color(red: 0.902, green: 0.800, blue: 0.627)  // gold #E6CCA0
        case .habits: return Color(red: 0.525, green: 0.773, blue: 0.847)          // sky #86C5D8
        case .dhikr: return Color(red: 0.624, green: 0.816, blue: 0.690)           // green #9FD0B0
        case .reviews, .learning, .hadith: return Color(red: 0.725, green: 0.541, blue: 0.878) // purple #B98AE0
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
        // The widget extension carries no AccentColor asset, so `.accentColor` here resolved
        // to system blue — a hue that belongs to no session kind and that the Lock Screen
        // button's dark label does not read against. An unknown kind takes the neutral token.
        default: return accent(.today)
        }
    }

    /// Per-axis colours for the balance radar, matching `balanceColor` in Today.kt so the
    /// widget and the screen label the same dimension the same way. Productivity and Spiritual
    /// deliberately take the label colour: the figure reads as one reading, and the per-axis
    /// tints are identifiers, not a second accent.
    static func balanceColor(_ key: String) -> Color {
        switch key {
        case "physical": return Color(red: 0.525, green: 0.796, blue: 0.635)    // dataGreen
        case "social": return Color(red: 0.463, green: 0.761, blue: 0.851)      // dataCyan
        case "financial": return Color(red: 0.878, green: 0.757, blue: 0.510)   // dataGold
        case "educational": return Color(red: 0.682, green: 0.565, blue: 0.886) // dataPurple
        default: return fg                                                       // productivity, spiritual
        }
    }

    /// An axis with nothing tracked is drawn in the hairline colour, never in its own hue —
    /// absence must not look like a measurement.
    static let untracked = sep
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

/// Six-dimension hexagon radar.
///
/// Two rules decide this figure, and both come from the balance domain rather than from taste:
///
///  1. An axis the app does not track yet arrives as `nil`, not `0`. It contributes no vertex
///     and no area; its spoke ends in a hollow tick at the outer ring. A reader with no finance
///     source must not see a measured failure on the financial axis.
///  2. The value is a **fan of wedges between adjacent tracked axes**, not one closed polygon.
///     A closed polygon still draws an edge across every untracked spoke, at whatever middle
///     radius its two neighbours happen to meet — and an edge crossing the financial spoke at
///     half radius reads as "financial, about 50%".
///
/// Geometry matches `RadarChart` in Draw.kt: first axis at −90°, the rest clockwise, radius
/// 0.82 of the half-size, four grid rings.
struct SurfaceRadar: View {
    let values: [Double?]
    let dotColors: [Color]
    let accent: Color
    var showDots: Bool = true

    private var axisCount: Int { values.count }
    private var trackedCount: Int { values.compactMap { $0 }.count }

    private func point(_ i: Int, _ fraction: Double, _ c: CGPoint, _ r: CGFloat) -> CGPoint {
        let a = (-90.0 + Double(i) * 360.0 / Double(max(axisCount, 1))) * .pi / 180
        let clamped = CGFloat(min(max(fraction, 0), 1))
        return CGPoint(x: c.x + CGFloat(cos(a)) * r * clamped, y: c.y + CGFloat(sin(a)) * r * clamped)
    }

    private func ring(_ f: Double, _ c: CGPoint, _ r: CGFloat) -> Path {
        Path { p in
            for i in 0..<axisCount {
                let pt = point(i, f, c, r)
                if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
            }
            p.closeSubpath()
        }
    }

    /// Filled area between neighbouring tracked axes. A pair with an untracked member is skipped,
    /// so an untracked axis occupies no area at all.
    private func wedges(_ c: CGPoint, _ r: CGFloat) -> Path {
        Path { p in
            for i in 0..<axisCount {
                let j = (i + 1) % axisCount
                guard let a = values[i], let b = values[j] else { continue }
                p.move(to: c)
                p.addLine(to: point(i, a, c, r))
                p.addLine(to: point(j, b, c, r))
                p.closeSubpath()
            }
        }
    }

    private func edges(_ c: CGPoint, _ r: CGFloat) -> Path {
        Path { p in
            for i in 0..<axisCount {
                let j = (i + 1) % axisCount
                guard let a = values[i], let b = values[j] else { continue }
                p.move(to: point(i, a, c, r))
                p.addLine(to: point(j, b, c, r))
            }
        }
    }

    var body: some View {
        GeometryReader { geo in
            let size = min(geo.size.width, geo.size.height)
            let c = CGPoint(x: geo.size.width / 2, y: geo.size.height / 2)
            let r = size / 2 * 0.82
            ZStack {
                ForEach([0.25, 0.5, 0.75, 1.0], id: \.self) { f in
                    ring(f, c, r).stroke(SurfaceDesign.track, lineWidth: 1)
                }
                ForEach(values.indices, id: \.self) { i in
                    Path { p in p.move(to: c); p.addLine(to: point(i, 1, c, r)) }
                        .stroke(SurfaceDesign.track, lineWidth: 1)
                }
                // Fewer than three tracked axes cannot make a shape; the rows carry the values.
                if trackedCount >= 3 {
                    wedges(c, r).fill(accent.opacity(0.28))
                    edges(c, r).stroke(accent, style: StrokeStyle(lineWidth: 1.6, lineCap: .round, lineJoin: .round))
                }
                if showDots {
                    ForEach(values.indices, id: \.self) { i in
                        if let v = values[i] {
                            Circle().fill(dotColors.indices.contains(i) ? dotColors[i] : accent)
                                .frame(width: 5, height: 5)
                                .position(point(i, v, c, r))
                        } else {
                            Circle().stroke(SurfaceDesign.untracked, lineWidth: 1)
                                .frame(width: 5, height: 5)
                                .position(point(i, 1, c, r))
                        }
                    }
                }
            }
        }
    }
}
