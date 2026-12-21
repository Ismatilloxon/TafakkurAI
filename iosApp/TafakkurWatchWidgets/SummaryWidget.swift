import SwiftUI
import WidgetKit

private struct SummaryEntry: TimelineEntry {
    let date: Date
    let card: WatchSummaries.Card?
    let language: String?
    let refresh: String
}

private struct SummaryProvider: TimelineProvider {
    let kind: SurfaceKind

    func placeholder(in context: Context) -> SummaryEntry {
        SummaryEntry(date: Date(), card: nil, language: nil, refresh: PrayerStyle.text("summary.refresh", nil))
    }

    private func entry(at date: Date, batch: WatchSummaries?, schedule: PrayerSchedule?) -> SummaryEntry {
        let card = batch?.visible(at: date).first { $0.kind == kind }
        return SummaryEntry(date: date, card: card, language: schedule?.language,
                            refresh: PrayerStyle.text("summary.refresh", schedule))
    }

    func getSnapshot(in context: Context, completion: @escaping (SummaryEntry) -> Void) {
        completion(entry(at: Date(), batch: context.isPreview ? nil : SummaryCache.read(), schedule: PrayerCache.read()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<SummaryEntry>) -> Void) {
        let now = Date()
        let batch = SummaryCache.read()
        let schedule = PrayerCache.read()
        let current = entry(at: now, batch: batch, schedule: schedule)
        if let batch, current.card != nil {
            let expired = entry(at: batch.expiry, batch: nil, schedule: schedule)
            completion(Timeline(entries: [current, expired], policy: .after(batch.expiry)))
        } else {
            completion(Timeline(entries: [current], policy: .after(now.addingTimeInterval(1800))))
        }
    }
}

private struct SummaryAccessory: View {
    @Environment(\.widgetFamily) private var family
    let kind: SurfaceKind
    let entry: SummaryEntry

    var body: some View {
        Group {
            if let card = entry.card {
                switch family {
                case .accessoryInline:
                    Label(card.subtitle, systemImage: kind.symbol)
                case .accessoryCircular:
                    if let progress = card.progress {
                        Gauge(value: progress) { Image(systemName: kind.symbol) } currentValueLabel: {
                            Text(progress, format: .percent.precision(.fractionLength(0)))
                        }.gaugeStyle(.accessoryCircular)
                    } else {
                        VStack(spacing: 1) {
                            Image(systemName: kind.symbol)
                            Text(card.title).font(.caption2).lineLimit(1).minimumScaleFactor(0.6)
                        }
                    }
                default:
                    SummaryView(card: card, compact: true)
                }
            } else if family == .accessoryRectangular {
                Text(entry.refresh).font(.caption2).minimumScaleFactor(0.75)
            } else {
                Image(systemName: kind.symbol).accessibilityLabel(entry.refresh)
            }
        }
        .privacySensitive()
        .environment(\.locale, Locale(identifier: entry.language ?? Locale.current.identifier))
        .widgetURL(URL(string: "tafakkur://watch/\(kind.rawValue)"))
        .containerBackground(PrayerStyle.night, for: .widget)
    }
}

struct SummaryWidget: Widget {
    let kind: SurfaceKind
    init(kind: SurfaceKind) { self.kind = kind }
    init() { kind = .today }

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "tafakkur.watch.\(kind.rawValue)", provider: SummaryProvider(kind: kind)) {
            SummaryAccessory(kind: kind, entry: $0)
        }
        .configurationDisplayName(Text(LocalizedStringKey(kind.titleKey), tableName: "Watch"))
        .description(Text("summary.description", tableName: "Watch"))
        .supportedFamilies([.accessoryRectangular, .accessoryCircular, .accessoryInline])
    }
}
