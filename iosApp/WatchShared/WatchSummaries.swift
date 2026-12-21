import Foundation

/// Separate lifetime from public times. No identifiers, routes, actions or journal entries.
struct WatchSummaries: Codable, Equatable {
    static let contextKey = "tafakkur.summaries.v1"
    let generated: Date
    let expiry: Date
    let zone: String
    let cards: [Card]

    struct Card: Codable, Equatable, Identifiable {
        let kind: SurfaceKind
        let title: String
        let subtitle: String
        let progress: Double?
        let dimensions: [Dimension]
        var id: String { kind.rawValue }
    }

    struct Dimension: Codable, Equatable {
        let name: String
        let value: Double?
    }

    func visible(at date: Date, in zone: TimeZone = .current) -> [Card] {
        guard self.zone == zone.identifier, date >= generated.addingTimeInterval(-60), date < expiry else { return [] }
        return cards
    }
}
