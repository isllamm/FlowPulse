import AppIntents
import SwiftUI
import WidgetKit

struct GlanceEntry: TimelineEntry {
    let date: Date
    let data: GlanceData
}

/// Reads the snapshot the app writes to the App Group. The app reloads timelines on every change.
struct GlanceProvider: TimelineProvider {
    func placeholder(in context: Context) -> GlanceEntry { GlanceEntry(date: .now, data: .empty) }
    func getSnapshot(in context: Context, completion: @escaping (GlanceEntry) -> Void) {
        completion(GlanceEntry(date: .now, data: GlanceStore.load()))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<GlanceEntry>) -> Void) {
        let entry = GlanceEntry(date: .now, data: GlanceStore.load())
        completion(Timeline(entries: [entry], policy: .after(.now.addingTimeInterval(30 * 60))))
    }
}

struct WaterWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "FlowPulseWater", provider: GlanceProvider()) { entry in
            WaterWidgetView(data: entry.data)
                .glanceLanguage(entry.data.lang)
                .containerBackground(for: .widget) { WidgetGlassBackground() }
        }
        .configurationDisplayName("Water & focus")
        .description("Today's water and focus, with a one-tap +250 ml.")
        .supportedFamilies([.systemSmall, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

/// Frosted glass for the Home Screen (system material + soft aqua light, design-guide §3).
struct WidgetGlassBackground: View {
    var body: some View {
        ZStack {
            Rectangle().fill(.ultraThinMaterial)
            RadialGradient(colors: [GlassPalette.accent.opacity(0.35), .clear], center: .topLeading, startRadius: 0, endRadius: 160)
            RadialGradient(colors: [GlassPalette.shimmer.opacity(0.25), .clear], center: .bottomTrailing, startRadius: 0, endRadius: 140)
        }
    }
}

struct WaterWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let data: GlanceData

    var body: some View {
        switch family {
        case .accessoryCircular:
            Gauge(value: data.fraction) {
                Image(systemName: "drop.fill")
            } currentValueLabel: {
                Text(data.waterShort).font(GlanceFont.font(11, .semibold, data.lang, relativeTo: .caption2)).monospacedDigit()
            }
            .gaugeStyle(.accessoryCircular)
            .widgetURL(GlanceConfig.waterURL)
            .accessibilityLabel(String(format: GlanceText.t(.waterA11y, data.lang), data.waterText))

        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 2) {
                Label(data.flowTitle, systemImage: data.isBreakOpen ? "sparkles" : "drop.fill")
                    .font(GlanceFont.headline(data.lang))
                Text(data.waterText).monospacedDigit()
                ProgressView(value: data.fraction)
            }
            .widgetURL(GlanceConfig.waterURL)

        case .accessoryInline:
            Label("\(data.waterText) · \(data.flowTitle)", systemImage: "drop")

        default: // systemSmall
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 6) {
                    Circle().fill(data.isBreakOpen ? GlassPalette.shimmer : GlassPalette.accent).frame(width: 7, height: 7)
                    Text(data.flowTitle).font(GlanceFont.caption(data.lang, .semibold)).foregroundStyle(.secondary)
                }
                Text(data.waterShort)
                    .font(GlanceFont.font(30, .semibold, data.lang, relativeTo: .largeTitle)).monospacedDigit()
                Text(data.goalText)
                    .font(GlanceFont.caption(data.lang)).foregroundStyle(.secondary)
                ProgressView(value: data.fraction).tint(GlassPalette.accent)
                Spacer(minLength: 0)
                Button(intent: LogWaterIntent(milliliters: 250)) {
                    Label(GlanceText.t(.plus250, data.lang), systemImage: "drop.fill")
                        .font(GlanceFont.caption(data.lang, .semibold))
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(GlassPalette.accentDeep)
                .accessibilityLabel(GlanceText.t(.log250A11y, data.lang))
            }
        }
    }
}

#Preview(as: .systemSmall) {
    WaterWidget()
} timeline: {
    GlanceEntry(date: .now, data: .empty)
}
