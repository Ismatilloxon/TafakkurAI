import Foundation

/// Presentation-only cache. All mutations are owned by the shared domain command bridge.
struct SurfaceSnapshot: Codable {
    let schemaVersion: Int
    let userId: String
    let localDate: String
    let language: String
    let generatedAtMs: Int64
    let validUntilMs: Int64
    let signedIn: Bool
    let cards: [SurfaceCard]
    let sessions: [SurfaceSession]
    let strings: [String: String]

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
    let items: [SurfaceItem]
    let actions: [SurfaceAction]
    private var scheduledUpdates: [SurfaceCardUpdate]? = nil
    var updates: [SurfaceCardUpdate] { scheduledUpdates ?? [] }

    private enum CodingKeys: String, CodingKey {
        case kind, title, subtitle, detail, route, progress, items, actions
        case scheduledUpdates = "updates"
    }

    func effective(at date: Date) -> SurfaceCard {
        guard let update = updates.filter({ Double($0.atMs) / 1000 <= date.timeIntervalSince1970 }).max(by: { $0.atMs < $1.atMs }) else { return self }
        return SurfaceCard(kind: kind, title: title, subtitle: update.subtitle, detail: detail,
                           route: route, progress: progress, items: update.items, actions: update.actions)
    }
}
struct SurfaceCardUpdate: Codable {
    let atMs: Int64
    let subtitle: String
    let items: [SurfaceItem]
    let actions: [SurfaceAction]
}
struct SurfaceItem: Codable, Identifiable {
    let id: String
    let title: String
    let subtitle: String
    let route: String
    let completed: Bool
    let action: SurfaceAction?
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

    /// ActivityKit allows 4 KB dynamic payloads. Bound display text and retain only intact commands.
    var activityPresentation: SurfaceSession {
        SurfaceSession(id: id, kind: kind, title: String(title.prefix(80)), subtitle: String(subtitle.prefix(100)),
                       route: route, status: status, startedAtMs: startedAtMs, endsAtMs: endsAtMs,
                       expiresAtMs: expiresAtMs, remainingSeconds: remainingSeconds, completed: completed, total: total,
                       actions: Array(actions.filter { $0.command.utf8.count <= 768 }.prefix(2)).map {
                           SurfaceAction(title: String($0.title.prefix(40)), command: $0.command, symbol: $0.symbol)
                       })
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

enum SurfaceKind: String, CaseIterable {
    case today, prayer, quran, habits, dhikr, reviews, learning, journal, finance, balance
    var titleKey: String { "surface.\(rawValue).title" }
    var route: String {
        switch self {
        case .reviews: return "learn"
        case .learning: return "learn"
        default: return rawValue
        }
    }
    var symbol: String {
        switch self {
        case .today: return "checklist"
        case .prayer: return "moon.stars.fill"
        case .quran: return "book.closed.fill"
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

    static func text(_ key: String, language: String? = nil) -> String {
        let bundle: Bundle
        if let language, let path = Bundle.main.path(forResource: language, ofType: "lproj"), let localized = Bundle(path: path) {
            bundle = localized
        } else { bundle = .main }
        return bundle.localizedString(forKey: key, value: nil, table: "NativeSurfaces")
    }
}
