import SwiftUI
import WidgetKit

struct SummaryView: View {
    let card: WatchSummaries.Card
    let compact: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: compact ? 2 : 6) {
            HStack {
                Label(card.title, systemImage: card.kind.symbol)
                    .lineLimit(1).minimumScaleFactor(0.7)
                Spacer(minLength: 1)
                if let fraction = card.progress {
                    Text(fraction, format: .percent.precision(.fractionLength(0)))
                        .monospacedDigit()
                }
            }
            .font(compact ? .caption.bold() : .headline)
            .foregroundStyle(PrayerStyle.gold)
            .widgetAccentable()
            if compact && !card.dimensions.isEmpty {
                HStack(alignment: .bottom, spacing: 4) {
                    ForEach(card.dimensions, id: \.name) { axis in
                        VStack(spacing: 1) {
                            if let value = axis.value {
                                Text(value, format: .percent.precision(.fractionLength(0)))
                                    .font(.system(size: 10)).minimumScaleFactor(0.6).lineLimit(1)
                            }
                            Capsule().fill(.primary.opacity(axis.value == nil ? 0.25 : 0.9))
                                .frame(height: max(1, min(1, axis.value ?? 0) * 12))
                        }
                        .accessibilityElement(children: .combine)
                        .accessibilityLabel(axis.name)
                    }
                }
            } else {
                Text(card.subtitle).font(compact ? .caption2 : .body)
                    .lineLimit(compact ? 2 : nil)
                    .minimumScaleFactor(0.75)
                if !compact {
                    ForEach(card.dimensions, id: \.name) { axis in
                        HStack {
                            Text(axis.name)
                            Spacer()
                            if let value = axis.value {
                                Text(value, format: .percent.precision(.fractionLength(0)))
                            } else {
                                Text(verbatim: "—")
                            }
                        }.font(.caption).accessibilityElement(children: .combine)
                    }
                }
            }
        }
        .privacySensitive()
    }
}
