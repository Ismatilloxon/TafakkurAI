import SwiftUI
import WidgetKit

/// Home and Lock Screen rendering for the verse and hadith rotations.
///
/// These two kinds are the only widgets in the product whose content *is* the point — every
/// other one is a summary of the reader's own activity, and a reader glances at it. So they
/// get their own view rather than a row in `GenericHome`: scripture needs the Arabic face, a
/// right-to-left paragraph, a size that shrinks to fit rather than truncating, and a citation
/// that is always visible.
///
/// Everything drawn here still comes from the shared snapshot. The Arabic arrives in the
/// card's `detail`, the translation or study summary in its `subtitle`, and the citation in
/// the single item's `title`. Nothing is composed, abbreviated or translated on this side.
struct ScriptureHome: View {
    let kind: SurfaceKind
    let card: SurfaceCard
    let family: WidgetFamily
    let accent: Color
    let title: String
    /// The scope notice for a hadith; empty for a verse, which needs none.
    var note: String = ""

    private var arabic: String { card.detail }
    private var meaning: String { card.subtitle }
    private var citation: String { card.items.first?.title ?? "" }
    private var kept: Bool { card.items.first?.completed == true }

    var body: some View {
        VStack(alignment: .leading, spacing: family == .systemSmall ? 5 : 8) {
            header
            if !arabic.isEmpty {
                ScriptureArabic(text: arabic, family: family)
            }
            if !meaning.isEmpty, family != .systemSmall || arabic.isEmpty {
                Text(meaning)
                    .font(family == .systemLarge ? .footnote : .caption2)
                    .foregroundStyle(SurfaceDesign.fg2)
                    .lineLimit(family == .systemLarge ? 6 : 3)
                    .minimumScaleFactor(0.9)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
            if family == .systemLarge, !note.isEmpty {
                Text(note)
                    .font(.caption2)
                    .foregroundStyle(SurfaceDesign.fg3)
                    .lineLimit(3)
            }
        }
        // One element, read as one sentence. Four stops — title, Arabic, meaning, citation —
        // would make VoiceOver read the Arabic in whatever voice the reader's language uses,
        // in the middle of a sweep through their Home Screen.
        .accessibilityElement(children: .combine)
        .accessibilityLabel([title, meaning, citation].filter { !$0.isEmpty }.joined(separator: ", "))
    }

    private var header: some View {
        HStack(spacing: 6) {
            Image(systemName: kind.symbol).font(.caption2.weight(.bold)).foregroundStyle(accent)
            if family != .systemSmall {
                Text(title).font(.caption.weight(.semibold)).foregroundStyle(accent).lineLimit(1)
            }
            Spacer(minLength: 0)
            if kept {
                Image(systemName: "bookmark.fill")
                    .font(.caption2)
                    .foregroundStyle(accent)
                    .accessibilityHidden(true)
            }
            Text(citation)
                .font(.caption2)
                .foregroundStyle(SurfaceDesign.fg2)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
    }
}

/// Arabic scripture, set in the bundled Amiri Quran face.
///
/// `Font.custom(_:size:)` rather than `.system`: Amiri Quran is the only face in this bundle
/// that renders harakat, and the system Arabic face silently drops them — an unpointed ayah is
/// wrong, not merely plainer. If the face ever fails to register, SwiftUI falls back to the
/// system font, so the verse still reads; it just loses its marks.
///
/// `minimumScaleFactor` rather than a line limit: a long ayah must stay whole. Scaling shrinks
/// Al-Baqarah 282 to fit a medium widget, where truncation would cut scripture mid-sentence.
struct ScriptureArabic: View {
    let text: String
    let family: WidgetFamily

    private var size: CGFloat {
        switch family {
        case .systemSmall: return 15
        case .systemLarge: return 22
        default: return 18
        }
    }

    private var lines: Int {
        switch family {
        case .systemSmall: return 4
        case .systemLarge: return 10
        default: return 5
        }
    }

    var body: some View {
        Text(text)
            .font(.custom("Amiri Quran", size: size))
            // Arabic ascenders and the marks above them need room Latin copy does not; this
            // matches the 2.0 multiplier the in-app reader uses, expressed as extra leading.
            .lineSpacing(size * 0.5)
            .multilineTextAlignment(.trailing)
            .environment(\.layoutDirection, .rightToLeft)
            .foregroundStyle(SurfaceDesign.fg)
            .lineLimit(lines)
            .minimumScaleFactor(0.55)
            .frame(maxWidth: .infinity, alignment: .trailing)
            .fixedSize(horizontal: false, vertical: true)
    }
}

/// The Lock Screen rectangle for a verse or a hadith.
///
/// The title and the short citation share the top line; the two lines below are the
/// meaning itself, cut with an ellipsis where it does not fit. Vibrant monochrome. The
/// Arabic is deliberately absent here: at accessory size with no colour, pointed Arabic is a
/// grey smudge, and a verse a reader cannot read is worse than the line that cites it.
struct ScriptureAccessory: View {
    let card: SurfaceCard
    let shortTitle: String
    let symbol: String

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            // Title and citation share one line, so both remaining lines belong to the text
            // itself. The citation is already the short form — "An-Nisa 4:75", not "An-Nisa
            // surasi 4:75" — because that is what fits beside the title at this width.
            HStack(alignment: .firstTextBaseline, spacing: 4) {
                // Caption weight, not headline: at headline size "Qur'on" and a citation do
                // not both fit this width, and the name was the half that got cut to "…".
                // Both now scale instead of truncating, and the name keeps the priority.
                Label(shortTitle, systemImage: symbol)
                    .font(.caption.weight(.semibold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                    .layoutPriority(1)
                Spacer(minLength: 2)
                if let citation = card.items.first?.title, !citation.isEmpty {
                    Text(citation)
                        .font(.caption2)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
            }
            if !card.subtitle.isEmpty {
                // The shorter header buys a third line for the verse itself, and a small
                // amount of scaling before the tail is cut: a reader at arm's length can
                // still read 0.8 of caption, and an ayah that ends mid-word reads as broken.
                Text(card.subtitle)
                    .font(.caption)
                    .lineLimit(3)
                    .minimumScaleFactor(0.8)
                    .truncationMode(.tail)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(
            [shortTitle, card.subtitle, card.items.first?.title ?? ""]
                .filter { !$0.isEmpty }
                .joined(separator: ", ")
        )
    }
}
