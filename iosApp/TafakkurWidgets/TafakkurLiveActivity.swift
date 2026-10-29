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
                    Text(context.state.session.title).font(.headline).lineLimit(1).privacySensitive()
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 8) {
                        Text(context.isStale ? SurfaceText.text("surface.refresh", language: context.state.language) : context.state.session.subtitle).font(.caption).lineLimit(1).privacySensitive()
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

private struct SurfaceActivityView: View {
    let context: ActivityViewContext<SurfaceActivityAttributes>
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Label(context.state.session.title, systemImage: context.state.session.symbol).font(.headline).lineLimit(2)
                Spacer(minLength: 8)
                SessionProgressView(session: context.state.session, language: context.state.language, stale: context.isStale)
                    .font(.title2).monospacedDigit()
            }.privacySensitive()
            Text(context.isStale ? SurfaceText.text("surface.refresh", language: context.state.language) : context.state.session.subtitle).font(.caption).foregroundStyle(.secondary).lineLimit(2).privacySensitive()
            SessionActionsView(session: context.state.session, stale: context.isStale)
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
                Label(action.title, systemImage: action.systemImage).font(.subheadline).frame(minHeight: 44)
            }
            .buttonStyle(.bordered)
            .tint(surfaceAccent(kind))
            .accessibilityLabel(action.title)
        } else {
            Button(intent: SurfaceCommandIntent(command: action.command)) {
                Label(action.title, systemImage: action.systemImage).font(.subheadline).frame(minHeight: 44)
            }
            .buttonStyle(.borderedProminent)
            .tint(surfaceAccent(kind))
            .accessibilityLabel(action.title)
        }
    }
}

private func surfaceAccent(_ kind: String) -> Color { SurfaceDesign.sessionAccent(kind) }
