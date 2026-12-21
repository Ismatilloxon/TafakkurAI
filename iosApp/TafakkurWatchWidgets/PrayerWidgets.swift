import SwiftUI
import WidgetKit

struct PrayerEntry: TimelineEntry {
    let date: Date
    let schedule: PrayerSchedule?
    var next: SurfacePrayerSlot? { schedule?.next(at: date) }
    var today: [SurfacePrayerSlot] { schedule?.today(at: date) ?? [] }
}

struct PrayerProvider: TimelineProvider {
    func placeholder(in context: Context) -> PrayerEntry {
        PrayerEntry(date: Date(), schedule: nil)
    }

    func getSnapshot(in context: Context, completion: @escaping (PrayerEntry) -> Void) {
        completion(PrayerEntry(date: Date(), schedule: PrayerCache.read()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<PrayerEntry>) -> Void) {
        let now = Date()
        let schedule = PrayerCache.read()
        let dates = [now] + (schedule?.transitions(after: now) ?? [])
        let entries = dates.map { PrayerEntry(date: $0, schedule: schedule) }
        // WidgetKit animates the bounded timer itself. A new schedule triggers an
        // explicit reload, including when it arrives before this timeline ends.
        completion(Timeline(entries: entries, policy: .after(max(dates.last ?? now, now.addingTimeInterval(3600)))))
    }
}

private struct NextPrayerView: View {
    @Environment(\.widgetFamily) private var family
    let entry: PrayerEntry

    var body: some View {
        Group {
            if let next = entry.next {
                switch family {
                case .accessoryInline:
                    Text(verbatim: "\(next.name) \(next.displayTime)")
                case .accessoryCorner:
                    Text(verbatim: next.displayTime).monospacedDigit().widgetCurvesContent()
                        .widgetLabel { Text(next.name) }
                case .accessoryCircular:
                    VStack(spacing: 1) {
                        Text(next.name).widgetAccentable()
                        Text(next.displayTime).bold().monospacedDigit()
                        PrayerCountdown(now: entry.date, prayer: next)
                    }
                    .multilineTextAlignment(.center)
                    .font(.system(.caption2, design: .rounded))
                    .lineLimit(1).minimumScaleFactor(0.55)
                default:
                    VStack(alignment: .leading, spacing: 1) {
                        HStack(spacing: 4) {
                            Image(systemName: "moon.stars.fill").accessibilityHidden(true)
                            Text(next.name)
                            Spacer(minLength: 2)
                            Text(next.displayTime).monospacedDigit()
                        }
                        .foregroundStyle(PrayerStyle.gold).widgetAccentable()
                        .font(.headline).lineLimit(1).minimumScaleFactor(0.7)
                        PrayerCountdown(now: entry.date, prayer: next)
                            .font(.system(.title3, design: .rounded, weight: .semibold))
                    }
                }
            } else if family == .accessoryRectangular {
                RefreshView(entry: entry)
            } else {
                Image(systemName: "iphone").accessibilityLabel(PrayerStyle.text("refresh", entry.schedule))
            }
        }
        .environment(\.locale, Locale(identifier: entry.schedule?.language ?? Locale.current.identifier))
        .widgetURL(URL(string: "tafakkur://watch/prayer"))
        .containerBackground(PrayerStyle.night, for: .widget)
    }
}

private struct RefreshView: View {
    let entry: PrayerEntry
    var body: some View {
        Text(PrayerStyle.text("refresh", entry.schedule)).font(.caption2).minimumScaleFactor(0.75)
    }
}

private struct DayView: View {
    let entry: PrayerEntry

    var body: some View {
        let times = entry.today
        Group {
            if times.isEmpty {
                RefreshView(entry: entry)
            } else {
                HStack(alignment: .top, spacing: 8) {
                    column(times.prefix(3))
                    column(times.dropFirst(3))
                }
                .font(.system(.caption2, design: .rounded))
                .lineLimit(1)
                .minimumScaleFactor(0.65)
            }
        }
        .widgetURL(URL(string: "tafakkur://watch/prayer"))
        .containerBackground(PrayerStyle.night, for: .widget)
    }

    private func column(_ times: ArraySlice<SurfacePrayerSlot>) -> some View {
        VStack(spacing: 1) {
            ForEach(times) { slot in
                let active = slot == entry.next
                HStack(spacing: 2) {
                    Text(slot.name)
                    Spacer(minLength: 0)
                    Text(slot.displayTime).monospacedDigit().layoutPriority(1)
                }
                .fontWeight(active ? .bold : .regular)
                .foregroundStyle(active ? PrayerStyle.gold : .primary)
                .widgetAccentable(active)
                .accessibilityElement(children: .combine)
            }
        }
        .frame(maxWidth: .infinity)
    }
}

struct NextPrayerWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "tafakkur.watch.next", provider: PrayerProvider()) { NextPrayerView(entry: $0) }
            .configurationDisplayName(Text("next", tableName: "Watch"))
            .description(Text("next.description", tableName: "Watch"))
            .supportedFamilies([.accessoryRectangular, .accessoryCircular, .accessoryInline, .accessoryCorner])
    }
}

struct PrayerTimesWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "tafakkur.watch.times", provider: PrayerProvider()) { DayView(entry: $0) }
            .configurationDisplayName(Text("today", tableName: "Watch"))
            .description(Text("today.description", tableName: "Watch"))
            .supportedFamilies([.accessoryRectangular])
    }
}

@main
struct PrayerWidgets: WidgetBundle {
    var body: some Widget {
        NextPrayerWidget()
        PrayerTimesWidget()
        SummaryWidget(kind: .today)
        SummaryWidget(kind: .quran)
        SummaryWidget(kind: .habits)
        SummaryWidget(kind: .dhikr)
        SummaryWidget(kind: .reviews)
        SummaryWidget(kind: .learning)
        SummaryWidget(kind: .journal)
        SummaryWidget(kind: .finance)
        SummaryWidget(kind: .balance)
    }
}
