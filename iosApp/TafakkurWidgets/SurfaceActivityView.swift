import AppIntents
import SwiftUI

/// The Lock Screen face of a running session.
///
/// A reader glancing at this wants the card they are on, not the name of the folder it came
/// from: the title is the meaning being studied, and the collection is demoted to the small
/// line beside the icon. The counter at the top right already says "0 / 1", so the old
/// subtitle that spelled the same fraction out in words is gone — the room it took now goes
/// to the source text and its citation, which are the content the session is about.
///
/// The Lock Screen gives a Live Activity a fixed height budget (about 160pt), and anything
/// past it is clipped by the system rather than scrolled — which is what cut the counter off
/// the top right corner. So the card is built to a budget: four rows, a tight 4pt rhythm, and
/// the citation sharing its row with the action instead of taking one of its own.
/// Takes the values it draws, not the ActivityKit context, so the layout can be rendered and
/// measured against the Lock Screen's height budget outside a running activity.
struct SurfaceActivityView: View {
    let session: SurfaceSession
    let language: String
    let stale: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            // Centre-aligned, not baseline-aligned: the counter is set larger than the label
            // beside it, and on a baseline its ascender rises out of the row's own box.
            HStack(alignment: .center, spacing: 6) {
                Image(systemName: session.symbol)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(surfaceAccent(session.kind))
                Text(session.headline.isEmpty ? SurfaceText.text("surface.session", language: language) : session.headline)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(surfaceAccent(session.kind))
                    .lineLimit(1)
                    .truncationMode(.tail)
                Spacer(minLength: 8)
                SessionProgressView(session: session, language: language, stale: stale)
                    .font(.subheadline.weight(.semibold))
                    .monospacedDigit()
                    .fixedSize()
                    .layoutPriority(1)
            }.privacySensitive()

            if stale {
                Text(SurfaceText.text("surface.refresh", language: language))
                    .font(.caption).foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                // What is being studied right now, in full where it fits.
                Text(session.title)
                    .font(.callout.weight(.semibold))
                    .lineLimit(2)
                    .minimumScaleFactor(0.85)
                    .fixedSize(horizontal: false, vertical: true)
                    .privacySensitive()
                if !session.detail.isEmpty {
                    // Amiri Quran is the only bundled face that keeps the harakat; the system
                    // Arabic face drops them, and an unpointed ayah is wrong, not plainer.
                    // One line at a readable size beats two lines shrunk past legibility.
                    Text(session.detail)
                        .font(.custom("Amiri Quran", size: 15))
                        .multilineTextAlignment(.trailing)
                        .environment(\.layoutDirection, .rightToLeft)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                        .privacySensitive()
                }
            }

            // Citation and action share the last row: on the Lock Screen a row of its own for
            // each costs height the card does not have, and the button needs no full width to
            // keep a 44pt target.
            HStack(alignment: .center, spacing: 10) {
                if !stale, showsCaption {
                    // The citation is the part that yields: an action whose words are cut
                    // ("Se…") is no longer a control the reader can trust.
                    Text(caption)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .truncationMode(.tail)
                        .layoutPriority(0)
                        .privacySensitive()
                }
                Spacer(minLength: 0)
                SessionActionsView(session: session, stale: stale)
                    .fixedSize(horizontal: true, vertical: false)
                    .layoutPriority(1)
            }
            .padding(.top, 1)
        }
    }

    /// The citation for the source text, falling back to the session's own subtitle.
    private var caption: String { session.note.isEmpty ? session.subtitle : session.note }

    /// A quoted text keeps its citation whatever else is on the row — scripture shown without
    /// its source is not something this app puts on a Lock Screen. The subtitle is only a
    /// restatement of the counter above it, so it is what gives way when two actions crowd
    /// the row.
    private var showsCaption: Bool {
        guard !caption.isEmpty else { return false }
        return !session.note.isEmpty || session.actions.count < 2
    }
}

struct SessionProgressView: View {
    let session: SurfaceSession
    let language: String
    let stale: Bool
    var body: some View {
        Group {
            if stale {
                Image(systemName: "arrow.clockwise").accessibilityLabel(SurfaceText.text("surface.refresh", language: language))
            } else if session.status == "running", session.isTimed, let end = session.endDate, end > Date() {
                Text(timerInterval: min(Date(timeIntervalSince1970: Double(session.startedAtMs) / 1000), end)...end, countsDown: true)
                    .multilineTextAlignment(.trailing)
            } else if session.isTimed {
                Text(Duration.seconds(max(0, session.remainingSeconds)), format: .time(pattern: .minuteSecond))
                    .accessibilityLabel(session.status == "paused" ? SurfaceText.text("surface.paused", language: language) : session.title)
                    .accessibilityValue(SurfaceText.remainingTime(session.remainingSeconds, language: language))
            } else {
                Text(String(format: SurfaceText.text("surface.progress", language: language), locale: Locale(identifier: language), session.completed, session.total))
            }
        }
    }
}

struct SessionActionsView: View {
    let session: SurfaceSession
    let stale: Bool

    /// ActivityKit payloads carry at most two commands; a third would not survive the trim.
    private var visibleActions: [SurfaceAction] {
        guard !stale, session.status != "completed" else { return [] }
        return Array(session.actions.prefix(2))
    }

    var body: some View {
        // An empty HStack still claims the stack's spacing, which left a gap under a completed
        // or stale session where a button used to be.
        if !visibleActions.isEmpty {
            HStack(spacing: 8) {
                // Keyed by position: two commands can repeat within one payload, and a
                // duplicated ForEach id draws the first action twice.
                ForEach(Array(visibleActions.enumerated()), id: \.offset) { index, action in
                    SessionActionButton(action: action, kind: session.kind, prominent: index == 0)
                }
            }
        }
    }
}

struct SessionActionButton: View {
    let action: SurfaceAction
    let kind: String
    /// The first action of a session is the one the reader reaches for; a bordered button
    /// tinted against the Lock Screen's own material reads as disabled, so the lead action
    /// takes the filled style and any second action takes the quiet one.
    var prominent: Bool = true

    @ViewBuilder
    var body: some View {
        if prominent {
            Button(intent: SurfaceCommandIntent(command: action.command)) {
                actionLabel
            }
            .buttonStyle(.borderedProminent)
            .buttonBorderShape(.capsule)
            .controlSize(.small)
            .tint(surfaceAccent(kind))
            .foregroundStyle(.black)
            .accessibilityLabel(action.title)
        } else {
            Button(intent: SurfaceCommandIntent(command: action.command)) {
                actionLabel
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.capsule)
            .controlSize(.small)
            .tint(SurfaceDesign.track)
            .foregroundStyle(surfaceAccent(kind))
            .accessibilityLabel(action.title)
        }
    }

    /// Small, and only as wide as its words: the content is what the reader came for, and the
    /// control still keeps a 44pt tap target by padding, not by stretching across the card.
    private var actionLabel: some View {
        Label(action.title, systemImage: action.systemImage)
            .font(.caption.weight(.semibold))
            .lineLimit(1)
            .padding(.horizontal, 4)
            .padding(.vertical, 5)
            .frame(minHeight: 30)
    }
}

func surfaceAccent(_ kind: String) -> Color { SurfaceDesign.sessionAccent(kind) }
