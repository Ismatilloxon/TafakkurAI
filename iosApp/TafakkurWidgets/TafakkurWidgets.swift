import SwiftUI
import WidgetKit

@MainActor
struct SurfaceWidget: Widget {
    let kind: SurfaceKind
    init() { kind = .today }
    init(kind: SurfaceKind) { self.kind = kind }
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "tafakkur.\(kind.rawValue)", provider: SurfaceTimelineProvider()) { entry in
            SurfaceWidgetView(kind: kind, entry: entry)
        }
        .configurationDisplayName(Text(LocalizedStringKey(kind.titleKey), tableName: "NativeSurfaces"))
        .description(Text(LocalizedStringKey(kind.descriptionKey), tableName: "NativeSurfaces"))
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryInline, .accessoryCircular, .accessoryRectangular])
    }
}

@main
struct TafakkurWidgets: WidgetBundle {
    var body: some Widget {
        SurfaceWidget(kind: .today)
        SurfaceWidget(kind: .prayer)
        SurfaceWidget(kind: .quran)
        SurfaceWidget(kind: .ayah)
        SurfaceWidget(kind: .hadith)
        SurfaceWidget(kind: .habits)
        SurfaceWidget(kind: .dhikr)
        SurfaceWidget(kind: .reviews)
        SurfaceWidget(kind: .learning)
        SurfaceWidget(kind: .journal)
        SurfaceWidget(kind: .finance)
        SurfaceWidget(kind: .balance)
        TafakkurLiveActivity()
    }
}
