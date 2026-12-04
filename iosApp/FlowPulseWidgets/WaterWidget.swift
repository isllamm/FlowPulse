import AppIntents
import SwiftUI
import WidgetKit

struct GlanceEntry: TimelineEntry {
    let date: Date
    let data: GlanceData
}

/// Reads the snapshot the app writes to the App Group. The app reloads timelines when visible fields change.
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
                .containerBackground(for: .widget) { WidgetCalmBackground() }
        }
        .configurationDisplayName("Water & focus")
        .description("Today's water, quick-log vessels, undo, pause, and smart breaks.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

/// Calm matte Sand surface for Home Screen widgets (docs/design-guide.md §2–3).
struct WidgetCalmBackground: View {
    var body: some View {
        GlassPalette.surface
    }
}

/// Flat calm progress bar without shimmer or gradients (docs/design-guide.md §3).
struct CalmProgressBar: View {
    let fraction: Double
    let fill: Color
    let track: Color

    var body: some View {
        GeometryReader { geo in
            let clamped = min(max(fraction, 0), 1)
            ZStack(alignment: .leading) {
                Capsule().fill(track)
                Capsule().fill(fill).frame(width: max(0, geo.size.width * clamped))
            }
        }
        .frame(height: 6)
    }
}

struct WaterWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let data: GlanceData

    private var statusDotColor: Color {
        if data.isPaused || data.isDayOff || data.flow == "Meeting" { return GlassPalette.textSecondary }
        if data.isBreakOpen || data.isDue { return GlassPalette.due }
        return GlassPalette.accent
    }

    private var summaryColor: Color {
        if data.remainingMl == 0 || data.pace == "GoalReached" { return GlassPalette.accent }
        if !data.isDayOff && data.pace == "Behind" { return GlassPalette.dueText }
        return GlassPalette.textSecondary
    }

    private var accessorySymbol: String {
        if data.isPaused { return "pause.circle" }
        if data.isBreakOpen { return "leaf.fill" }
        return "drop.fill"
    }

    var body: some View {
        switch family {
        case .accessoryCircular:
            Gauge(value: data.fraction) {
                Image(systemName: accessorySymbol)
            } currentValueLabel: {
                Text(data.waterShort)
                    .font(GlanceFont.font(10, .semibold, data.lang, relativeTo: .caption2))
                    .monospacedDigit()
                    .minimumScaleFactor(0.75)
            }
            .gaugeStyle(.accessoryCircular)
            .widgetURL(GlanceConfig.waterURL)
            .accessibilityLabel(String(format: GlanceText.t(.waterA11y, data.lang), data.waterText))

        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 3) {
                Label(data.flowTitle, systemImage: accessorySymbol)
                    .font(GlanceFont.caption(data.lang, .semibold))
                    .lineLimit(1)
                Text(data.waterText)
                    .font(GlanceFont.subheadline(data.lang, .semibold))
                    .monospacedDigit()
                ProgressView(value: data.fraction)
            }
            .widgetURL(GlanceConfig.waterURL)

        case .accessoryInline:
            Label("\(data.waterText) · \(data.flowTitle)", systemImage: accessorySymbol)

        case .systemLarge:
            VStack(alignment: .leading, spacing: 12) {
                WidgetHeaderRow(data: data, dotColor: statusDotColor, compactToggle: false)

                HStack(alignment: .firstTextBaseline) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(data.waterShort)
                            .font(GlanceFont.font(32, .semibold, data.lang, relativeTo: .largeTitle))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .monospacedDigit()
                        Text(data.goalText)
                            .font(GlanceFont.caption(data.lang))
                            .foregroundStyle(GlassPalette.textSecondary)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text("\(Int(data.fraction * 100))%")
                            .font(GlanceFont.title3(data.lang, .semibold))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .monospacedDigit()
                        Text(data.statusSummary)
                            .font(GlanceFont.caption(data.lang, .medium))
                            .foregroundStyle(summaryColor)
                            .lineLimit(1)
                    }
                }

                CalmProgressBar(fraction: data.fraction, fill: GlassPalette.water, track: GlassPalette.track)

                HStack(spacing: 8) {
                    VesselWidgetButton(title: GlanceText.t(.sip, data.lang), ml: data.sipMl, data: data, primary: false)
                    VesselWidgetButton(title: GlanceText.t(.glass, data.lang), ml: data.glassMl, data: data, primary: true)
                    VesselWidgetButton(title: GlanceText.t(.bottle, data.lang), ml: data.bottleMl, data: data, primary: false)
                }

                Spacer(minLength: 0)

                Link(destination: data.recommendedRitualURL) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(GlanceText.t(.recommendedBreak, data.lang))
                                .font(GlanceFont.caption(data.lang))
                                .foregroundStyle(GlassPalette.textSecondary)
                            Text(data.recommendedBreakLabel)
                                .font(GlanceFont.subheadline(data.lang, .semibold))
                                .foregroundStyle(GlassPalette.textPrimary)
                        }
                        Spacer()
                        Image(systemName: GlanceText.isRTL(data.lang) ? "chevron.left" : "chevron.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(GlassPalette.textSecondary)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .frame(maxWidth: .infinity)
                    .background(GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1))
                }

                if data.canUndo {
                    Button(intent: UndoLastWaterIntent()) {
                        Label(data.undoLabel(), systemImage: "arrow.uturn.backward")
                            .font(GlanceFont.caption(data.lang, .medium))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .frame(maxWidth: .infinity, minHeight: 36)
                            .background(GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(GlanceText.t(.undoA11y, data.lang))
                }
            }
            .widgetURL(GlanceConfig.waterURL)

        case .systemMedium:
            VStack(alignment: .leading, spacing: 8) {
                WidgetHeaderRow(data: data, dotColor: statusDotColor, compactToggle: false)

                HStack(alignment: .firstTextBaseline) {
                    Text(data.waterShort)
                        .font(GlanceFont.font(26, .semibold, data.lang, relativeTo: .title))
                        .foregroundStyle(GlassPalette.textPrimary)
                        .monospacedDigit()
                        .minimumScaleFactor(0.8)
                    Text(data.goalText)
                        .font(GlanceFont.caption(data.lang))
                        .foregroundStyle(GlassPalette.textSecondary)
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    Text(data.statusSummary)
                        .font(GlanceFont.caption(data.lang, .medium))
                        .foregroundStyle(summaryColor)
                        .lineLimit(1)
                    Text("· \(Int(data.fraction * 100))%")
                        .font(GlanceFont.caption(data.lang, .semibold))
                        .foregroundStyle(GlassPalette.textSecondary)
                        .monospacedDigit()
                }

                CalmProgressBar(fraction: data.fraction, fill: GlassPalette.water, track: GlassPalette.track)

                Spacer(minLength: 0)

                HStack(spacing: 6) {
                    Button(intent: LogWaterIntent(milliliters: data.glassMl)) {
                        Text(data.mlLabel(data.glassMl))
                            .font(GlanceFont.caption(data.lang, .semibold))
                            .foregroundStyle(GlassPalette.onAccent)
                            .lineLimit(1)
                            .frame(maxWidth: .infinity, minHeight: 36)
                            .background(GlassPalette.accent, in: RoundedRectangle(cornerRadius: 14))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(GlanceText.t(.log250A11y, data.lang))

                    Button(intent: LogWaterIntent(milliliters: data.bottleMl)) {
                        Text(data.mlLabel(data.bottleMl))
                            .font(GlanceFont.caption(data.lang, .medium))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .lineLimit(1)
                            .padding(.horizontal, 10)
                            .frame(minHeight: 36)
                            .background(GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    Link(destination: data.recommendedRitualURL) {
                        Text(data.recommendedBreakLabel)
                            .font(GlanceFont.caption(data.lang, .medium))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .lineLimit(1)
                            .frame(maxWidth: .infinity, minHeight: 36)
                            .background(GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1))
                    }

                    if data.canUndo {
                        Button(intent: UndoLastWaterIntent()) {
                            Image(systemName: "arrow.uturn.backward")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(GlassPalette.textPrimary)
                                .frame(width: 36, height: 36)
                                .background(GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(GlanceText.t(.undoA11y, data.lang))
                    }
                }
            }
            .widgetURL(GlanceConfig.waterURL)

        default: // systemSmall (no Link allowed inside systemSmall; Button(intent:) + widgetURL only)
            VStack(alignment: .leading, spacing: 6) {
                WidgetHeaderRow(data: data, dotColor: statusDotColor, compactToggle: true)

                Text(data.waterShort)
                    .font(GlanceFont.font(25, .semibold, data.lang, relativeTo: .title))
                    .foregroundStyle(GlassPalette.textPrimary)
                    .monospacedDigit()
                    .minimumScaleFactor(0.8)
                Text(data.statusSummary)
                    .font(GlanceFont.caption(data.lang, .medium))
                    .foregroundStyle(summaryColor)
                    .lineLimit(1)
                CalmProgressBar(fraction: data.fraction, fill: GlassPalette.water, track: GlassPalette.track)
                Spacer(minLength: 0)
                HStack(spacing: 6) {
                    Button(intent: LogWaterIntent(milliliters: data.glassMl)) {
                        Text(data.mlLabel(data.glassMl))
                            .font(GlanceFont.caption(data.lang, .semibold))
                            .foregroundStyle(GlassPalette.onAccent)
                            .lineLimit(1)
                            .frame(maxWidth: .infinity, minHeight: 36)
                            .background(GlassPalette.accent, in: RoundedRectangle(cornerRadius: 14))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(GlanceText.t(.log250A11y, data.lang))

                    if data.canUndo {
                        Button(intent: UndoLastWaterIntent()) {
                            Image(systemName: "arrow.uturn.backward")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(GlassPalette.textPrimary)
                                .frame(width: 36, height: 36)
                                .background(GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(GlanceText.t(.undoA11y, data.lang))
                    }
                }
            }
            .widgetURL(GlanceConfig.waterURL)
        }
    }
}

private struct WidgetHeaderRow: View {
    let data: GlanceData
    let dotColor: Color
    let compactToggle: Bool

    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(dotColor).frame(width: 7, height: 7)
            Text(data.flowTitle)
                .font(GlanceFont.caption(data.lang, .medium))
                .foregroundStyle(GlassPalette.textSecondary)
                .lineLimit(1)
            Spacer(minLength: 4)
            if !data.isDayOff {
                Button(intent: TogglePauseNudgesIntent()) {
                    if compactToggle {
                        Image(systemName: data.isPaused ? "play.fill" : "pause.fill")
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .frame(width: 24, height: 24)
                            .background(GlassPalette.background, in: Capsule())
                            .overlay(Capsule().stroke(GlassPalette.track, lineWidth: 1))
                    } else {
                        Text(GlanceText.t(data.isPaused ? .resume : .pause1h, data.lang))
                            .font(GlanceFont.caption(data.lang, .medium))
                            .foregroundStyle(GlassPalette.textPrimary)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(GlassPalette.background, in: Capsule())
                            .overlay(Capsule().stroke(GlassPalette.track, lineWidth: 1))
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel(GlanceText.t(.togglePauseA11y, data.lang))
            }
        }
    }
}

private struct VesselWidgetButton: View {
    let title: String
    let ml: Int
    let data: GlanceData
    let primary: Bool

    var body: some View {
        Button(intent: LogWaterIntent(milliliters: ml)) {
            VStack(spacing: 2) {
                Text(title)
                    .font(GlanceFont.caption(data.lang, .medium))
                    .foregroundStyle(primary ? GlassPalette.onAccent : GlassPalette.textSecondary)
                Text(data.mlLabel(ml))
                    .font(GlanceFont.subheadline(data.lang, .semibold))
                    .foregroundStyle(primary ? GlassPalette.onAccent : GlassPalette.textPrimary)
                    .monospacedDigit()
            }
            .frame(maxWidth: .infinity, minHeight: 52)
            .background(primary ? GlassPalette.accent : GlassPalette.background, in: RoundedRectangle(cornerRadius: 14))
            .overlay {
                if !primary {
                    RoundedRectangle(cornerRadius: 14).stroke(GlassPalette.track, lineWidth: 1)
                }
            }
        }
        .buttonStyle(.plain)
    }
}

#Preview(as: .systemSmall) {
    WaterWidget()
} timeline: {
    GlanceEntry(date: .now, data: .empty)
}
