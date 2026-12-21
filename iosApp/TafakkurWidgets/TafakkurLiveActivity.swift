import ActivityKit
import SwiftUI
import WidgetKit

struct TafakkurLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: SurfaceActivityAttributes.self) { context in
            SurfaceActivityView(context: context)
                .padding(16)
                .activityBackgroundTint(surfaceAccent(context.state.session.kind).opacity(0.14))
                .activitySystemActionForegroundColor(.primary)
                .widgetURL(SurfaceNavigation.url(route: context.state.session.route))
                .environment(\.locale, Locale(identifier: context.state.language))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label(SurfaceText.text("surface.session", language: context.state.language), systemImage: context.state.session.symbol)
                        .labelStyle(.iconOnly).font(.title3).foregroundStyle(surfaceAccent(context.state.session.kind)).padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    SessionProgressView(session: context.state.session, language: context.state.language, stale: context.isStale)
                        .font(.headline).monospacedDigit().privacySensitive()
                }
                DynamicIslandExpandedRegion(.center) {
                    Text(context.state.session.title).font(.subheadline.weight(.semibold)).lineLimit(2).minimumScaleFactor(0.8).privacySensitive()
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 8) {
                        Text(context.isStale
                             ? SurfaceText.text("surface.refresh", language: context.state.language)
                             : (context.state.session.note.isEmpty ? context.state.session.subtitle : context.state.session.note))
                            .font(.caption).lineLimit(1).privacySensitive()
                        SessionActionsView(session: context.state.session, stale: context.isStale)
                    }
                }
            } compactLeading: {
                Image(systemName: context.state.session.symbol).accessibilityLabel(context.state.session.title).privacySensitive()
            } compactTrailing: {
                SessionProgressView(session: context.state.session, language: context.state.language, stale: context.isStale)
                    .font(.caption).monospacedDigit().frame(maxWidth: 62).privacySensitive()
            } minimal: {
                Image(systemName: context.state.session.symbol).accessibilityLabel(context.state.session.title).privacySensitive()
            }
            .widgetURL(SurfaceNavigation.url(route: context.state.session.route))
            .keylineTint(surfaceAccent(context.state.session.kind))
        }
    }
}

/// The Lock Screen face of a running session.
///
/// A reader glancing at this wants the card they are on, not the name of the folder it came
/// from: the title is the meaning being studied, and the collection is demoted to the small
/// line beside the icon. The counter at the top right already says "0 / 1", so the old
/// subtitle that spelled the same fraction out in words is gone — the room it took now goes
/// to the source text and its citation, which are the content the session is about.
private struct SurfaceActivityView: View {
    let context: ActivityViewContext<SurfaceActivityAttributes>
    private var session: SurfaceSession { context.state.session }
    private var language: String { context.state.language }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Image(systemName: session.symbol)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(surfaceAccent(session.kind))
                Text(session.headline.isEmpty ? SurfaceText.text("surface.session", language: language) : session.headline)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(surfaceAccent(session.kind))
                    .lineLimit(1)
                Spacer(minLength: 8)
                SessionProgressView(session: session, language: language, stale: context.isStale)
                    .font(.headline).monospacedDigit()
            }.privacySensitive()

            if context.isStale {
                Text(SurfaceText.text("surface.refresh", language: language))
                    .font(.caption).foregroundStyle(.secondary)
            } else {
                // What is being studied right now, in full where it fits.
                Text(session.title)
                    .font(.headline)
                    .lineLimit(3)
                    .minimumScaleFactor(0.85)
                    .fixedSize(horizontal: false, vertical: true)
                    .privacySensitive()
                if !session.detail.isEmpty {
                    // Amiri Quran is the only bundled face that keeps the harakat; the system
                    // Arabic face drops them, and an unpointed ayah is wrong, not plainer.
                    Text(session.detail)
                        .font(.custom("Amiri Quran", size: 17))
                        .lineSpacing(8)
                        .multilineTextAlignment(.trailing)
                        .environment(\.layoutDirection, .rightToLeft)
                        .lineLimit(2)
                        .minimumScaleFactor(0.6)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                        .privacySensitive()
                }
                if !session.note.isEmpty {
                    Text(session.note)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                } else if !session.subtitle.isEmpty {
                    Text(session.subtitle)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .privacySensitive()
                }
            }

            SessionActionsView(session: session, stale: context.isStale)
        }
    }
}

private struct SessionProgressView: View {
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

private struct SessionActionsView: View {
    let session: SurfaceSession
    let stale: Bool
    var body: some View {
        HStack(spacing: 12) {
            if !stale, session.status != "completed" {
                ForEach(Array(session.actions.prefix(3)), id: \.command) { action in
                    SessionActionButton(action: action, kind: session.kind)
                }
            }
        }
    }
}

private struct SessionActionButton: View {
    let action: SurfaceAction
    let kind: String

    @ViewBuilder
    var body: some View {
        if action.symbol == "pause" || action.symbol == "stop" {
            Button(intent: SurfaceCommandIntent(command: action.command)) {
                actionLabel
            }
            .buttonStyle(.bordered)
            .controlSize(.small)
            .tint(surfaceAccent(kind))
            .accessibilityLabel(action.title)
        } else {
            Button(intent: SurfaceCommandIntent(command: action.command)) {
                actionLabel
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.small)
            .tint(surfaceAccent(kind))
            .accessibilityLabel(action.title)
        }
    }

    /// Small, and only as wide as its words: the content is what the reader came for, and the
    /// control still keeps a 44pt tap target by padding, not by stretching across the card.
    private var actionLabel: some View {
        Label(action.title, systemImage: action.systemImage)
            .font(.caption.weight(.semibold))
            .lineLimit(1)
            .padding(.vertical, 6)
            .frame(minHeight: 32)
    }
}

private func surfaceAccent(_ kind: String) -> Color { SurfaceDesign.sessionAccent(kind) }
