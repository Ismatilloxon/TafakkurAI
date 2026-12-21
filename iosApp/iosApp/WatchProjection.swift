import Foundation

extension WatchSummaries {
    init(_ snapshot: SurfaceSnapshot, now: Date = Date(), timeZone: TimeZone = .current) {
        let source = snapshot.isUsable(at: now, timeZone: timeZone) ? snapshot.cards : []
        // The KMP factory applies finance consent to the subtitle. Never forward
        // its individual entries, plan rows, habit names, review decks or sessions.
        let cards = source.compactMap { card -> Card? in
            guard let kind = SurfaceKind(rawValue: card.kind), kind != .prayer else { return nil }
            let axes = kind == .balance ? card.items.prefix(6).map {
                Dimension(name: $0.title, value: $0.value)
            } : []
            return Card(kind: kind, title: snapshot.strings["short.\(card.kind)"] ?? card.title,
                        subtitle: card.subtitle, progress: card.progress, dimensions: axes)
        }
        self.init(generated: Date(timeIntervalSince1970: Double(snapshot.generatedAtMs) / 1000),
                  expiry: Date(timeIntervalSince1970: Double(snapshot.validUntilMs) / 1000),
                  zone: timeZone.identifier, cards: cards)
    }
}
