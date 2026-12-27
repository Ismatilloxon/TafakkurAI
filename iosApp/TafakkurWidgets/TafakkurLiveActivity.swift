import ActivityKit
import SwiftUI
import WidgetKit

struct TafakkurLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: SurfaceActivityAttributes.self) { context in
            SurfaceActivityView(session: context.state.session, language: context.state.language, stale: context.isStale)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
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
