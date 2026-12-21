import SwiftUI

@main
struct TafakkurWatch: App {
    @StateObject private var receiver = WatchReceiver()
    @State private var path: [SurfaceKind] = []
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            NavigationStack(path: $path) {
                TimelineView(.everyMinute) { context in
                    PrayerDay(schedule: receiver.schedule, now: context.date, failed: receiver.failed,
                              cards: receiver.summaries?.visible(at: context.date) ?? [])
                }
                .navigationDestination(for: SurfaceKind.self) { kind in
                    TimelineView(.everyMinute) { context in
                        ScrollView {
                            if let card = receiver.summaries?.visible(at: context.date).first(where: { $0.kind == kind }) {
                                SummaryView(card: card, compact: false)
                            } else {
                                Text(PrayerStyle.text("summary.refresh", receiver.schedule))
                            }
                        }
                    }
                }
            }
            .environment(\.locale, Locale(identifier: receiver.schedule?.language ?? Locale.current.identifier))
            .onOpenURL { url in
                guard url.scheme == "tafakkur", url.host == "watch",
                      let kind = SurfaceKind(rawValue: url.lastPathComponent) else { return }
                path = kind == .prayer ? [] : [kind]
            }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active { receiver.refresh() }
            }
        }
        .backgroundTask(.watchConnectivity) { await receiver.receiveBackgroundUpdate() }
    }
}

private struct PrayerDay: View {
    let schedule: PrayerSchedule?
    let now: Date
    let failed: Bool
    let cards: [WatchSummaries.Card]

    var body: some View {
        let next = schedule?.next(at: now)
        let today = schedule?.today(at: now) ?? []
        ScrollView {
            VStack(alignment: .leading, spacing: 8) {
                if let next {
                    VStack(alignment: .leading, spacing: 4) {
                        Label(PrayerStyle.text("next", schedule), systemImage: "moon.stars.fill")
                            .font(.caption2).foregroundStyle(PrayerStyle.gold)
                        HStack {
                            Text(next.name).bold()
                            Spacer(minLength: 2)
                            Text(next.displayTime).monospacedDigit()
                        }
                        .minimumScaleFactor(0.75)
                        PrayerCountdown(now: now, prayer: next)
                            .font(.system(.title2, design: .rounded, weight: .semibold))
                            .foregroundStyle(PrayerStyle.gold)
                    }
                    .padding(10)
                    .background(PrayerStyle.night, in: RoundedRectangle(cornerRadius: 22))
                    .accessibilityElement(children: .combine)
                }
                if next == nil || failed {
                    Label(PrayerStyle.text(failed ? "error" : "refresh", schedule), systemImage: "iphone")
                        .font(.footnote)
                }
                if !today.isEmpty {
                    Text(PrayerStyle.text("today", schedule)).font(.caption).foregroundStyle(.secondary)
                    ForEach(today) { slot in
                        HStack {
                            Text(slot.name)
                            Spacer(minLength: 3)
                            Text(slot.displayTime).monospacedDigit()
                        }
                        .font(.body)
                        .foregroundStyle(slot == next ? PrayerStyle.gold : .primary)
                        .fontWeight(slot == next ? .bold : .regular)
                        .accessibilityElement(children: .combine)
                    }
                }
                ForEach(cards) { card in
                    NavigationLink(value: card.kind) {
                        Label(card.title, systemImage: card.kind.symbol)
                    }
                }
            }
            .padding(.horizontal, 5)
        }
        .environment(\.locale, Locale(identifier: schedule?.language ?? Locale.current.identifier))
    }
}
