import SwiftUI
import WidgetKit

struct SurfaceWidgetView: View {
    let kind: SurfaceKind
    let entry: SurfaceEntry
    @Environment(\.widgetFamily) private var family
    private var accent: Color { SurfaceDesign.accent(kind) }
    private var card: SurfaceCard? { entry.usable ? entry.snapshot?.cards.first { $0.kind == kind.rawValue }?.effective(at: entry.date) : nil }
    private var title: String { card?.title ?? SurfaceText.text(kind.titleKey, language: entry.snapshot?.language) }
    private var route: String { card?.route ?? kind.route }
    private var language: String { entry.snapshot?.language ?? Locale.current.identifier }
    private func text(_ key: String) -> String { SurfaceText.text(key, language: entry.snapshot?.language) }
    private var unavailable: String {
        if entry.preview { return text("surface.preview") }
        if entry.snapshot?.signedIn == false { return text("surface.sign_in") }
        if entry.snapshot != nil { return text("surface.refresh") }
        return text("surface.open_app")
    }
    private var isAccessory: Bool {
        family == .accessoryInline || family == .accessoryCircular || family == .accessoryRectangular
    }

    var body: some View {
        Group {
            switch family {
            case .accessoryInline:
                inlineLabel
            case .accessoryCircular:
                accessoryCircular
            case .accessoryRectangular:
                if kind == .prayer {
                    prayerAccessory
                } else if kind == .ayah || kind == .hadith, let card {
                    ScriptureAccessory(card: card, shortTitle: shortTitle, symbol: kind.symbol)
                } else {
                    accessoryRectangular
                }
            default:
                homeContent
            }
        }
        .widgetURL(SurfaceNavigation.url(route: route))
        .environment(\.locale, Locale(identifier: language))
        .tint(accent)
        .containerBackground(for: .widget) {
            if isAccessory { Color.clear } else { SurfaceDesign.cardBackground }
        }
    }

    // MARK: - Accessory (Lock Screen) — vibrant monochrome

    /// The short name, because an accessory header holds about 14 characters before it
    /// truncates mid-word — which is what "Qur’onni davo…" was.
    private var shortTitle: String {
        // The catalogs own these, so they arrive with the snapshot. The bundled full title is
        // the fallback for a snapshot that is missing or too old to carry them.
        entry.snapshot?.strings["short.\(kind.rawValue)"] ?? title
    }

    /// The Hijri reading for the day this snapshot describes, when the shared code wrote one.
    private var hijriDate: String? { entry.snapshot?.hijri.isEmpty == false ? entry.snapshot?.hijri : nil }

    /// "2 soat 13 daqiqa", recomputed for this entry's own minute.
    ///
    /// `entry.date` and not `Date()`: every minute-dated entry is rendered by WidgetKit at its
    /// own date, so reading the wall clock here would make all of them show the same figure.
    private var remaining: String? {
        guard let snapshot = entry.snapshot, let target = card?.nextDate else { return nil }
        return snapshot.remaining(until: target, now: entry.date)
    }

    @ViewBuilder private var inlineLabel: some View {
        // A prayer time is a public calendar, not something the reader wrote, so it is not
        // redacted on a locked screen. Everything else keeps its redaction.
        let text = card.map { $0.subtitle.isEmpty ? title : $0.subtitle } ?? unavailable
        if kind.isPublicContent {
            Label(text, systemImage: kind.symbol)
        } else {
            Label(text, systemImage: kind.symbol).privacySensitive()
        }
    }

    /// Three data lines and no chrome: the Hijri date, the next prayer with its clock time,
    /// and the time left. An icon and a title would cost the third line, and the reader
    /// already knows which widget they placed.
    private var prayerAccessory: some View {
        VStack(alignment: .leading, spacing: 1) {
            if let hijriDate {
                Text(hijriDate).font(.headline).lineLimit(1).minimumScaleFactor(0.8)
            }
            Text(card?.subtitle ?? unavailable).font(.caption).lineLimit(1)
            if let remaining {
                Text(remaining).font(.caption.monospacedDigit()).lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        // Three stacked lines would be three separate stops for VoiceOver. Read as one phrase
        // the tile says what it means: the day, the prayer, and the time left.
        .accessibilityElement(children: .combine)
        .accessibilityLabel([title, hijriDate, card?.subtitle ?? unavailable, remaining]
            .compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: ", "))
    }

    @ViewBuilder private var accessoryCircular: some View {
        // A prayer schedule is a public calendar; the reader's completion marks are not, and
        // those never reach an accessory family.
        let isPublic = kind.isPublicContent
        if let progress = card?.progress {
            Gauge(value: min(1, max(0, progress)), in: 0...1) { Image(systemName: kind.symbol) }
                .gaugeStyle(.accessoryCircularCapacity)
                .accessibilityLabel(title)
                .accessibilityValue(SurfaceText.percentage(progress, language: language))
                .privacySensitive(!isPublic)
        } else {
            ZStack { AccessoryWidgetBackground(); Image(systemName: kind.symbol) }
                .accessibilityLabel(title)
                .accessibilityValue([card?.subtitle ?? unavailable, remaining]
                    .compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: ", "))
                .privacySensitive(!isPublic)
        }
    }

    private var accessoryRectangular: some View {
        VStack(alignment: .leading) {
            Label(shortTitle, systemImage: kind.symbol).font(.headline)
            Text(card?.subtitle ?? unavailable).font(.caption).lineLimit(2)
            if let progress = card?.progress { Gauge(value: min(1, max(0, progress)), in: 0...1) { EmptyView() }.gaugeStyle(.accessoryLinearCapacity) }
        }.privacySensitive()
    }

    // MARK: - Home Screen

    @ViewBuilder private var homeContent: some View {
        if let card {
            switch kind {
            case .balance: BalanceHome(card: card, family: family, accent: accent)
            case .dhikr: DhikrHome(card: card, family: family, accent: accent, strings: entry.snapshot?.strings ?? [:])
            case .prayer: PrayerHome(card: card, family: family, accent: accent, title: title,
                                 hijriDate: hijriDate, remaining: remaining)
            case .ayah: ScriptureHome(kind: kind, card: card, family: family, accent: accent, title: title)
            case .hadith: ScriptureHome(kind: kind, card: card, family: family, accent: accent,
                                        title: title, note: text("surface.hadith.scope"))
            default: GenericHome(kind: kind, card: card, family: family, accent: accent, title: title)
            }
        } else {
            VStack(alignment: .leading, spacing: 8) {
                SurfaceHeader(title: title, systemImage: kind.symbol, accent: accent)
                Text(unavailable).font(.caption).foregroundStyle(SurfaceDesign.fg2)
                Spacer(minLength: 0)
                Image(systemName: kind.symbol).font(.title).foregroundStyle(accent.opacity(0.65)).accessibilityHidden(true)
            }
        }
    }
}

// MARK: - Generic (today, quran, habits, reviews, learning, journal, finance)

private struct GenericHome: View {
    let kind: SurfaceKind
    let card: SurfaceCard
    let family: WidgetFamily
    let accent: Color
    let title: String
    private var rows: Int { family == .systemLarge ? 5 : 2 }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SurfaceHeader(title: title, systemImage: kind.symbol, accent: accent,
                          trailing: family == .systemSmall ? nil : (card.detail.isEmpty ? nil : card.detail))
            if family == .systemSmall {
                small
            } else {
                medium
            }
        }
    }

    private var primaryAction: SurfaceAction? { card.actions.first ?? card.items.first(where: { $0.action != nil && !$0.completed })?.action }

    @ViewBuilder private var small: some View {
        Spacer(minLength: 0)
        if let progress = card.progress {
            SurfaceRing(progress: progress, color: accent, lineWidth: 7) {
                Text(SurfaceText.percentage(progress, language: Locale.current.identifier))
                    .font(.system(size: 17, weight: .bold)).monospacedDigit()
            }
            .frame(width: 74, height: 74)
            .frame(maxWidth: .infinity, alignment: .center)
            .privacySensitive()
        }
        if !card.subtitle.isEmpty {
            Text(card.subtitle).font(.subheadline.weight(.medium)).foregroundStyle(SurfaceDesign.fg).lineLimit(2).privacySensitive()
        }
        Spacer(minLength: 0)
        if let action = primaryAction { actionButton(action) }
    }

    @ViewBuilder private var medium: some View {
        if !card.subtitle.isEmpty, card.items.isEmpty || family == .systemLarge {
            Text(card.subtitle).font(.subheadline.weight(.medium)).foregroundStyle(SurfaceDesign.fg).lineLimit(2).privacySensitive()
        }
        if let progress = card.progress { SurfaceBar(progress: progress, color: accent, height: 6).privacySensitive() }
        if !card.items.isEmpty {
            VStack(spacing: 7) {
                ForEach(Array(card.items.prefix(rows))) { item in
                    SurfaceItemRow(item: item, fallbackRoute: card.route, accent: accent)
                }
            }
        } else if !card.detail.isEmpty, family == .systemLarge {
            Text(card.detail).font(.caption).foregroundStyle(SurfaceDesign.fg2).lineLimit(2).privacySensitive()
        }
        Spacer(minLength: 0)
        if let action = primaryAction { actionButton(action) }
    }

    private func actionButton(_ action: SurfaceAction) -> some View {
        Button(intent: SurfaceCommandIntent(command: action.command)) {
            Label(action.title, systemImage: action.systemImage).font(.caption.weight(.semibold)).frame(maxWidth: .infinity, minHeight: 36)
        }
        .buttonStyle(.borderedProminent).tint(accent).accessibilityLabel(action.title)
    }
}

// MARK: - Prayer (dots per recorded prayer)

private struct PrayerHome: View {
    let card: SurfaceCard
    let family: WidgetFamily
    let accent: Color
    let title: String
    var hijriDate: String? = nil
    var remaining: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            SurfaceHeader(title: title, systemImage: "moon.stars.fill", accent: accent,
                          trailing: family == .systemSmall ? nil : (card.detail.isEmpty ? nil : card.detail))
            // Which prayer is next, when it is, and how long is left: a calendar, not private
            // content, so these three lines are readable on a locked screen. The completion
            // marks below them are the reader’s own record and stay redacted.
            if let hijriDate, family != .systemSmall {
                Text(hijriDate).font(.caption).foregroundStyle(SurfaceDesign.fg2).lineLimit(1)
            }
            if !card.subtitle.isEmpty {
                Text(card.subtitle).font(family == .systemSmall ? .subheadline.weight(.semibold) : .subheadline).foregroundStyle(SurfaceDesign.fg).lineLimit(2)
            }
            if let remaining {
                Text(remaining)
                    .font(family == .systemSmall ? .title3.weight(.semibold).monospacedDigit() : .title3.monospacedDigit())
                    .foregroundStyle(accent).lineLimit(1).minimumScaleFactor(0.7)
            }
            Spacer(minLength: 0)
            if family == .systemSmall {
                HStack(spacing: 6) {
                    ForEach(card.items) { item in prayerDot(item, size: 16) }
                }.frame(maxWidth: .infinity).privacySensitive()
            } else {
                VStack(spacing: family == .systemLarge ? 7 : 5) {
                    ForEach(card.items) { item in prayerRow(item) }
                }
            }
        }
    }

    private func prayerDot(_ item: SurfaceItem, size: CGFloat) -> some View {
        Group {
            if item.completed {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(accent)
            } else {
                Circle().stroke(SurfaceDesign.fg3, lineWidth: 1.5)
            }
        }.frame(width: size, height: size)
    }

    private func prayerRow(_ item: SurfaceItem) -> some View {
        HStack(spacing: 10) {
            if let action = item.action, !item.completed {
                Button(intent: SurfaceCommandIntent(command: action.command)) {
                    prayerDot(item, size: 20).frame(minWidth: 44, minHeight: 44)
                }.buttonStyle(.plain).accessibilityLabel(item.title).accessibilityHint(action.title)
            } else {
                prayerDot(item, size: 20).accessibilityHidden(true)
            }
            Text(item.title).font(.subheadline.weight(item.completed ? .regular : .medium)).foregroundStyle(item.completed ? SurfaceDesign.fg2 : SurfaceDesign.fg)
            Spacer(minLength: 0)
            Text(item.subtitle).font(.caption.monospacedDigit()).foregroundStyle(SurfaceDesign.fg2)
        }.privacySensitive()
    }
}

// MARK: - Dhikr (Arabic phrase + adhkar progress)

private struct DhikrHome: View {
    let card: SurfaceCard
    let family: WidgetFamily
    let accent: Color
    let strings: [String: String]

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SurfaceHeader(title: card.title, systemImage: "circle.grid.3x3.fill", accent: accent,
                          trailing: family == .systemSmall ? nil : card.subtitle)
            if family == .systemSmall {
                Spacer(minLength: 0)
                if let progress = card.progress {
                    SurfaceRing(progress: progress, color: accent, lineWidth: 7) {
                        Image(systemName: "circle.grid.3x3.fill").foregroundStyle(accent)
                    }.frame(width: 68, height: 68).frame(maxWidth: .infinity)
                }
                Spacer(minLength: 0)
                if !card.subtitle.isEmpty {
                    Text(card.subtitle).font(.caption.monospacedDigit()).foregroundStyle(SurfaceDesign.fg2).frame(maxWidth: .infinity, alignment: .center).privacySensitive()
                }
            } else {
                if !card.detail.isEmpty {
                    Text(card.detail).font(.system(size: family == .systemLarge ? 26 : 20)).foregroundStyle(SurfaceDesign.fg)
                        .frame(maxWidth: .infinity, alignment: .trailing).environment(\.layoutDirection, .rightToLeft).privacySensitive()
                }
                if !card.subtitle.isEmpty {
                    Text(card.subtitle).font(.caption).foregroundStyle(SurfaceDesign.fg2).privacySensitive()
                }
                if let progress = card.progress { SurfaceBar(progress: progress, color: accent, height: 5).privacySensitive() }
                if family == .systemLarge {
                    VStack(spacing: 6) {
                        ForEach(card.items) { item in
                            HStack(spacing: 8) {
                                Image(systemName: item.completed ? "checkmark.circle.fill" : "circle").font(.caption).foregroundStyle(item.completed ? accent : SurfaceDesign.fg3)
                                Text(item.title).font(.caption).foregroundStyle(SurfaceDesign.fg)
                                Spacer(minLength: 0)
                                Text(item.subtitle).font(.caption2.monospacedDigit()).foregroundStyle(SurfaceDesign.fg2)
                            }.privacySensitive()
                        }
                    }
                }
                Spacer(minLength: 0)
                HStack(spacing: 8) {
                    ForEach(Array(card.actions.prefix(2)), id: \.command) { action in
                        Button(intent: SurfaceCommandIntent(command: action.command)) {
                            Label(action.title, systemImage: action.systemImage).font(.caption.weight(.semibold)).frame(maxWidth: .infinity, minHeight: 36)
                        }
                        .buttonStyle(.borderedProminent).tint(action.symbol == "plus" ? accent : SurfaceDesign.bg2)
                        .accessibilityLabel(action.title)
                    }
                }
            }
        }
    }
}

// MARK: - Balance (radar + dimension bars)

private struct BalanceHome: View {
    let card: SurfaceCard
    let family: WidgetFamily
    let accent: Color

    /// Typed axes straight from the snapshot. `nil` is untracked, and stays `nil` all the way
    /// into the figure — it is never coerced to zero on the way.
    private var values: [Double?] { card.items.map { $0.value } }
    private var dotColors: [Color] { card.items.map { SurfaceDesign.balanceColor($0.id) } }
    private var trackedCount: Int { card.items.compactMap { $0.value }.count }

    /// One sentence, built from the typed values, naming every axis in order. A chart is one
    /// accessibility element: VoiceOver reads the reading, not six coloured shapes.
    private var summary: String {
        ([card.title] + card.items.map { "\($0.title) \($0.subtitle)" }).joined(separator: ", ")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SurfaceHeader(title: card.title, systemImage: "chart.pie.fill", accent: accent,
                          trailing: card.items.isEmpty ? nil : "\(trackedCount)/\(card.items.count)")
            if card.items.isEmpty {
                Text(card.subtitle).font(.caption).foregroundStyle(SurfaceDesign.fg2)
                Spacer(minLength: 0)
            } else if family == .systemSmall {
                SurfaceRadar(values: values, dotColors: dotColors, accent: accent)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .privacySensitive()
                    .accessibilityElement()
                    .accessibilityLabel(summary)
            } else {
                HStack(spacing: 14) {
                    SurfaceRadar(values: values, dotColors: dotColors, accent: accent,
                                 showDots: family == .systemLarge)
                        .frame(width: family == .systemLarge ? 120 : 96,
                               height: family == .systemLarge ? 120 : 96)
                        .accessibilityHidden(true)
                    VStack(spacing: family == .systemLarge ? 7 : 6) {
                        ForEach(card.items) { item in
                            BalanceAxisRow(item: item)
                        }
                    }
                    .privacySensitive()
                    .accessibilityElement(children: .combine)
                    .accessibilityLabel(summary)
                }
            }
        }
    }
}

/// One axis: a dot, its name, its meter, its figure. An untracked axis keeps the row — the
/// reader is told the dimension exists and is not measured — but shows no dot fill, no bar
/// fill and no number, because none of those would be true.
private struct BalanceAxisRow: View {
    let item: SurfaceItem

    var body: some View {
        let tracked = item.value != nil
        let tint = tracked ? SurfaceDesign.balanceColor(item.id) : SurfaceDesign.untracked
        HStack(spacing: 7) {
            Group {
                if tracked { Circle().fill(tint) } else { Circle().strokeBorder(tint, lineWidth: 1) }
            }
            .frame(width: 7, height: 7)
            Text(item.title).font(.caption2).foregroundStyle(SurfaceDesign.fg2)
                .frame(width: 66, alignment: .leading)
            if let value = item.value {
                SurfaceBar(progress: value, color: SurfaceDesign.balanceColor(item.id), height: 4)
                Text("\(Int((value * 100).rounded()))").font(.caption2.monospacedDigit())
                    .foregroundStyle(SurfaceDesign.fg2).frame(width: 22, alignment: .trailing)
            } else {
                Text(item.subtitle).font(.caption2).foregroundStyle(SurfaceDesign.fg3)
                    .lineLimit(1).minimumScaleFactor(0.85)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

// MARK: - Shared row

private struct SurfaceItemRow: View {
    let item: SurfaceItem
    let fallbackRoute: String
    let accent: Color
    var body: some View {
        HStack(spacing: 8) {
            if let action = item.action, !item.completed {
                Button(intent: SurfaceCommandIntent(command: action.command)) {
                    Image(systemName: action.systemImage).frame(minWidth: 44, minHeight: 44)
                }.buttonStyle(.plain).tint(accent).accessibilityLabel(item.title).accessibilityHint(action.title)
            } else {
                Image(systemName: item.completed ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(item.completed ? accent : SurfaceDesign.fg3).accessibilityHidden(true)
            }
            Link(destination: SurfaceNavigation.url(route: item.route.isEmpty ? fallbackRoute : item.route)) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(item.title).font(.subheadline).foregroundStyle(item.completed ? SurfaceDesign.fg2 : SurfaceDesign.fg).lineLimit(1)
                    if !item.subtitle.isEmpty { Text(item.subtitle).font(.caption).foregroundStyle(SurfaceDesign.fg3).lineLimit(1) }
                }.frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
            }
        }.privacySensitive()
    }
}
