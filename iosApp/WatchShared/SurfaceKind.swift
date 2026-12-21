import Foundation

enum SurfaceKind: String, CaseIterable, Codable {
    case today, prayer, quran, ayah, hadith, habits, dhikr, reviews, learning, journal, finance, balance
    var titleKey: String { "surface.\(rawValue).title" }
    /// A plain `String`, never an interpolated literal: `LocalizedStringKey` is
    /// `ExpressibleByStringInterpolation`, so `LocalizedStringKey("a.\(x).b")` builds a *format*
    /// string with an argument. WidgetKit's `.description` rejects formatted text with a
    /// `fatalError`, which kills `getAllCurrentDescriptors` and removes every widget from the
    /// gallery. Building the `String` first picks `LocalizedStringKey(_ value: String)` instead.
    var descriptionKey: String { "surface.\(rawValue).description" }
    var route: String {
        switch self {
        case .reviews: return "learn"
        case .learning: return "learn"
        // Only the fallback. The rotation's own reference travels in the card's `route`, so a
        // widget tap opens the verse it was showing rather than wherever the rotation has got to.
        case .ayah: return "quran"
        case .hadith: return "study:hadith"
        default: return rawValue
        }
    }
    var symbol: String {
        switch self {
        case .today: return "checklist"
        case .prayer: return "moon.stars.fill"
        case .quran: return "book.closed.fill"
        case .ayah: return "text.book.closed.fill"
        case .hadith: return "quote.opening"
        case .habits: return "checkmark.circle"
        case .dhikr: return "circle.grid.3x3.fill"
        case .reviews: return "rectangle.on.rectangle"
        case .learning: return "graduationcap.fill"
        case .journal: return "square.and.pencil"
        case .finance: return "chart.bar.fill"
        case .balance: return "chart.pie.fill"
        }
    }
}

extension SurfaceKind {
    /// Kinds whose content is published scripture rather than anything the reader wrote.
    ///
    /// Redaction keeps a reader's journal, finances and completion marks off a locked screen.
    /// A verse of the Qurʼan is none of those, and blurring it would hide the one thing the
    /// reader put the widget there to read.
    var isPublicContent: Bool { self == .prayer || self == .ayah || self == .hadith }
}
