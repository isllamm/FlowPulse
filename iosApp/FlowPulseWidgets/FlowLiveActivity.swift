import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

/// Lock Screen banner + Dynamic Island (plan §7).
/// Calm matte Sage & Sand styling on system Live Activity surfaces.
struct FlowLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FlowActivityAttributes.self) { context in
            LockScreenGlance(data: context.state.glance)
                .padding(16)
                .glanceLanguage(context.state.lang)
                .activityBackgroundTint(GlassPalette.surface)
                .activitySystemActionForegroundColor(GlassPalette.accent)
        } dynamicIsland: { context in
            let data = context.state.glance
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    FlowBadge(data: data, darkPill: true)
                        .padding(.leading, 4)
                        .glanceLanguage(data.lang)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(data.waterText)
                        .font(GlanceFont.callout(data.lang, .semibold))
                        .foregroundStyle(GlassPalette.islandTextPrimary)
                        .monospacedDigit()
                        .glanceLanguage(data.lang)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 10) {
                        StrainBar(percent: data.strainPercent, due: data.isDue, lang: data.lang, darkPill: true)
                        GlanceButtons(data: data, darkPill: true)
                    }
                    .glanceLanguage(data.lang)
                }
            } compactLeading: {
                Image(systemName: data.isPaused ? "pause.circle" : (data.isBreakOpen ? "leaf.fill" : "drop.fill"))
                    .foregroundStyle(data.isBreakOpen || data.isDue ? GlassPalette.islandDue : GlassPalette.islandAccent)
            } compactTrailing: {
                Text("\(Int(data.fraction * 100))%")
                    .font(GlanceFont.footnote(data.lang, .semibold))
                    .monospacedDigit()
                    .foregroundStyle(GlassPalette.islandAccent)
            } minimal: {
                Image(systemName: data.isPaused ? "pause.circle" : (data.isBreakOpen ? "leaf.fill" : "drop.fill"))
                    .foregroundStyle(data.isBreakOpen || data.isDue ? GlassPalette.islandDue : GlassPalette.islandAccent)
            }
            .widgetURL(GlanceConfig.waterURL)
            .keylineTint(GlassPalette.islandAccent)
        }
    }
}

struct LockScreenGlance: View {
    let data: GlanceData

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                FlowBadge(data: data, darkPill: false)
                Spacer()
                Text(data.waterText)
                    .font(GlanceFont.title3(data.lang, .semibold))
                    .foregroundStyle(GlassPalette.textPrimary)
                    .monospacedDigit()
            }
            StrainBar(percent: data.strainPercent, due: data.isDue, lang: data.lang, darkPill: false)
            GlanceButtons(data: data, darkPill: false)
        }
    }
}

struct FlowBadge: View {
    let data: GlanceData
    let darkPill: Bool

    private var dotColor: Color {
        if data.isPaused || data.isDayOff || data.flow == "Meeting" {
            return darkPill ? GlassPalette.islandTextSecondary : GlassPalette.textSecondary
        }
        if data.isBreakOpen || data.isDue {
            return darkPill ? GlassPalette.islandDue : GlassPalette.due
        }
        return darkPill ? GlassPalette.islandAccent : GlassPalette.accent
    }

    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(dotColor).frame(width: 8, height: 8)
            Text(data.flowTitle)
                .font(GlanceFont.subheadline(data.lang, .semibold))
                .foregroundStyle(darkPill ? GlassPalette.islandTextPrimary : GlassPalette.textPrimary)
        }
        .accessibilityElement(children: .combine)
    }
}

/// Highest strain (eyes, water, wrists, neck). Muted ochre when due — never red.
struct StrainBar: View {
    let percent: Int
    let due: Bool
    var lang: String = "ar"
    var darkPill: Bool = false

    var body: some View {
        let labelColor = darkPill ? GlassPalette.islandTextSecondary : GlassPalette.textSecondary
        let fillColor = due
            ? (darkPill ? GlassPalette.islandDue : GlassPalette.due)
            : (darkPill ? GlassPalette.islandAccent : GlassPalette.accent)
        let trackColor = darkPill ? GlassPalette.islandTrack : GlassPalette.track

        HStack(spacing: 8) {
            Text(GlanceText.t(.strain, lang))
                .font(GlanceFont.caption(lang))
                .foregroundStyle(labelColor)
            CalmProgressBar(fraction: Double(percent) / 100, fill: fillColor, track: trackColor)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(format: GlanceText.t(due ? .strainDueA11y : .strainA11y, lang), percent))
    }
}

struct GlanceButtons: View {
    let data: GlanceData
    var darkPill: Bool = false

    var body: some View {
        let secondaryBg = darkPill ? GlassPalette.islandSurface : GlassPalette.background
        let secondaryBorder = darkPill ? GlassPalette.islandTrack : GlassPalette.track
        let secondaryFg = darkPill ? GlassPalette.islandTextPrimary : GlassPalette.textPrimary
        let primaryBg = darkPill ? GlassPalette.islandAccent : GlassPalette.accent
        let primaryFg = darkPill ? GlassPalette.islandOnAccent : GlassPalette.onAccent

        HStack(spacing: 10) {
            Link(destination: data.recommendedRitualURL) {
                Text(data.recommendedBreakLabel)
                    .font(GlanceFont.footnote(data.lang, .medium))
                    .foregroundStyle(secondaryFg)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, minHeight: 38)
                    .background(secondaryBg, in: RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(secondaryBorder, lineWidth: 1))
            }
            Button(intent: LogWaterIntent(milliliters: data.glassMl)) {
                Text(data.mlLabel(data.glassMl))
                    .font(GlanceFont.footnote(data.lang, .semibold))
                    .foregroundStyle(primaryFg)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, minHeight: 38)
                    .background(primaryBg, in: RoundedRectangle(cornerRadius: 14))
            }
            .buttonStyle(.plain)
            .accessibilityLabel(GlanceText.t(.log250A11y, data.lang))
        }
    }
}
