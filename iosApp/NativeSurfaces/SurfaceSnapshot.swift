import Foundation

/// Presentation-only cache. All mutations are owned by the shared domain command bridge.
struct SurfaceSnapshot: Codable {
    let schemaVersion: Int
    let userId: String
    let localDate: String
    /// The same civil day on the tabular Islamic calendar, localized by the shared code.
    /// Optional because snapshots written before this field exists must still decode.
    let hijriDate: String?
    let language: String
    let generatedAtMs: Int64
    let validUntilMs: Int64
    let signedIn: Bool
    let cards: [SurfaceCard]
    let sessions: [SurfaceSession]
    let strings: [String: String]
    var prayerSchedule: [SurfacePrayerSlot]? = nil

    func isUsable(at date: Date = Date(), timeZone: TimeZone = .current) -> Bool {
        let nowMs = Int64(date.timeIntervalSince1970 * 1000)
        guard schemaVersion == 1, signedIn, !userId.isEmpty, generatedAtMs > 0,
              generatedAtMs <= nowMs + 60_000, validUntilMs > nowMs else { return false }
        // A timezone or clock change can move to another civil day before the cached expiry.
        // Never expose the previous day's private content or advertise unusable daily commands.
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.timeZone = timeZone
        formatter.dateFormat = "yyyy-MM-dd"
        return localDate == formatter.string(from: date)
    }
    func permits(commandJSON: String, at date: Date = Date()) -> Bool {
        guard isUsable(at: date), let data = commandJSON.data(using: .utf8),
              let command = try? JSONDecoder().decode(SurfaceCommandEnvelope.self, from: data) else { return false }
        return !command.id.isEmpty && command.userId == userId && command.localDate == localDate
    }
    func text(_ key: String) -> String { strings[key] ?? SurfaceText.text(key, language: language) }

    /// The localized Hijri reading, or empty when this snapshot predates the field.
    var hijri: String { hijriDate ?? "" }

    /// "2 soat 13 daqiqa" for a countdown that re-renders every minute.
    ///
    /// The words come from the shared catalogs as templates; only the numbers are produced
    /// here, because a widget redraws without waking the shared code. Foundation's own
    /// `.units` formatting is deliberately not used: it would bypass the four catalogs and
    /// fall back to English for a language iOS does not carry.
    func remaining(until target: Date, now: Date) -> String {
        let seconds = Int(target.timeIntervalSince(now).rounded(.down))
        guard seconds >= 60 else { return text("remainingNow") }
        let minutes = seconds / 60
        let hours = minutes / 60
        guard hours > 0 else {
            return text("remainingM").replacingOccurrences(of: "{0}", with: SurfaceText.number(minutes, language: language))
        }
        return text("remainingHm")
            .replacingOccurrences(of: "{0}", with: SurfaceText.number(hours, language: language))
            .replacingOccurrences(of: "{1}", with: SurfaceText.number(minutes % 60, language: language))
    }
}

private struct SurfaceCommandEnvelope: Decodable {
    let id: String
    let userId: String
    let localDate: String
}

struct SurfaceCard: Codable {
    let kind: String
    let title: String
    let subtitle: String
    let detail: String
    let route: String
    let progress: Double?
    /// The instant this card counts down to. Never parsed out of `subtitle`, which is
    /// localized display text whose separator, clock convention and digits all vary.
    let nextAtMs: Int64?
    let items: [SurfaceItem]
    let actions: [SurfaceAction]
    private var scheduledUpdates: [SurfaceCardUpdate]? = nil
    var updates: [SurfaceCardUpdate] { scheduledUpdates ?? [] }

    private enum CodingKeys: String, CodingKey {
        case kind, title, subtitle, detail, route, progress, nextAtMs, items, actions
        case scheduledUpdates = "updates"
    }

    var nextDate: Date? { nextAtMs.map { Date(timeIntervalSince1970: Double($0) / 1000) } }

    func effective(at date: Date) -> SurfaceCard {
        guard let update = updates.filter({ Double($0.atMs) / 1000 <= date.timeIntervalSince1970 }).max(by: { $0.atMs < $1.atMs }) else { return self }
        return SurfaceCard(kind: kind, title: title, subtitle: update.subtitle, detail: detail,
                           route: route, progress: progress, nextAtMs: update.nextAtMs,
                           items: update.items, actions: update.actions)
    }
}
struct SurfaceCardUpdate: Codable {
    let atMs: Int64
    let subtitle: String
    let items: [SurfaceItem]
    let actions: [SurfaceAction]
    let nextAtMs: Int64?
}
struct SurfaceItem: Codable, Identifiable {
    let id: String
    let title: String
    let subtitle: String
    let route: String
    let completed: Bool
    let action: SurfaceAction?
    /// Typed 0...1 measure from the shared snapshot; nil means untracked, which is not zero.
    /// Charts read this. They never parse `subtitle`, which is localized display text.
    let value: Double?
}
struct SurfaceAction: Codable, Hashable {
    let title: String
    let command: String
    let symbol: String
    var systemImage: String {
        switch symbol {
        case "check": return "checkmark.circle"
        case "play": return "play.fill"
        case "pause": return "pause.fill"
        case "stop": return "stop.fill"
        case "plus": return "plus"
        default: return "arrow.up.right"
        }
    }
}
struct SurfaceSession: Codable, Hashable, Identifiable {
    let id: String
    let kind: String
    let title: String
    let subtitle: String
    let route: String
    let status: String
    let startedAtMs: Int64
    let endsAtMs: Int64?
    var expiresAtMs: Int64? = nil
    let remainingSeconds: Int
    let completed: Int
    let total: Int
    let actions: [SurfaceAction]
    /// Context line above the title — the collection a studied card belongs to. Optional
    /// because snapshots written before these fields exist must still decode.
    var headlineText: String? = nil
    /// Source text of what is being studied right now; Arabic for scripture.
    var detailText: String? = nil
    /// Localized citation for `detailText`.
    var noteText: String? = nil

    private enum CodingKeys: String, CodingKey {
        case id, kind, title, subtitle, route, status, startedAtMs, endsAtMs, expiresAtMs
        case remainingSeconds, completed, total, actions
        case headlineText = "headline", detailText = "detail", noteText = "note"
    }

    var headline: String { headlineText ?? "" }
    var detail: String { detailText ?? "" }
    var note: String { noteText ?? "" }

    /// ActivityKit allows 4 KB dynamic payloads. Bound display text and retain only intact commands.
    var activityPresentation: SurfaceSession {
        SurfaceSession(id: id, kind: kind, title: String(title.prefix(80)), subtitle: String(subtitle.prefix(100)),
                       route: route, status: status, startedAtMs: startedAtMs, endsAtMs: endsAtMs,
                       expiresAtMs: expiresAtMs, remainingSeconds: remainingSeconds, completed: completed, total: total,
                       actions: Array(actions.filter { $0.command.utf8.count <= 768 }.prefix(2)).map {
                           SurfaceAction(title: String($0.title.prefix(40)), command: $0.command, symbol: $0.symbol)
                       },
                       headlineText: String(headline.prefix(60)),
                       detailText: String(detail.prefix(320)),
                       noteText: String(note.prefix(60)))
    }
    var expiryDate: Date {
        let boundedEnd = startedAtMs + (7 * 60 + 59) * 60 * 1000
        return Date(timeIntervalSince1970: Double(min(expiresAtMs ?? boundedEnd, boundedEnd)) / 1000)
    }
    var endDate: Date? { endsAtMs.map { Date(timeIntervalSince1970: Double($0) / 1000) } }
    var isTimed: Bool { kind == "focus" || kind == "break" || kind == "prayer" }
    var symbol: String {
        switch kind {
        case "focus": return "timer"
        case "break": return "cup.and.saucer.fill"
        case "prayer": return "moon.stars.fill"
        case "dhikr", "adhkar": return "circle.grid.3x3.fill"
        default: return "rectangle.on.rectangle"
        }
    }
}

enum SurfaceNavigation {
    static func url(route: String) -> URL {
        var components = URLComponents()
        components.scheme = "tafakkur"
        components.host = "surface"
        // Routes are one opaque path token, never commands.
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "_-"))
        components.percentEncodedPath = "/" + (route.addingPercentEncoding(withAllowedCharacters: allowed) ?? "today")
        return components.url ?? URL(string: "tafakkur://surface/today")!
    }
}

enum SurfaceText {
    static func percentage(_ progress: Double, language: String) -> String {
        let formatter = NumberFormatter()
        formatter.locale = Locale(identifier: language)
        formatter.numberStyle = .percent
        formatter.maximumFractionDigits = 0
        return formatter.string(from: NSNumber(value: min(1, max(0, progress)))) ?? ""
    }

    static func remainingTime(_ seconds: Int, language: String) -> String {
        Duration.seconds(max(0, seconds)).formatted(.units(allowed: [.minutes, .seconds], width: .wide).locale(Locale(identifier: language)))
    }

    /// Digits in the reader's language: an Arabic or Persian locale does not write "47".
    static func number(_ value: Int, language: String) -> String {
        let formatter = NumberFormatter()
        formatter.locale = Locale(identifier: language)
        formatter.numberStyle = .decimal
        formatter.usesGroupingSeparator = false
        return formatter.string(from: NSNumber(value: value)) ?? "\(value)"
    }

    static func text(_ key: String, language: String? = nil) -> String {
        let bundle: Bundle
        if let language, let path = Bundle.main.path(forResource: language, ofType: "lproj"), let localized = Bundle(path: path) {
            bundle = localized
        } else { bundle = .main }
        return bundle.localizedString(forKey: key, value: nil, table: "NativeSurfaces")
    }
}
