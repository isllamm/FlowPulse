import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

/// Lock Screen banner + Dynamic Island (plan §7).
/// Glass look via the system Lock Screen material; custom blur is not allowed in widgets.
struct FlowLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FlowActivityAttributes.self) { context in
            LockScreenGlance(data: context.state.glance)
                .padding(16)
                .glanceLanguage(context.state.lang)
                .activitySystemActionForegroundColor(GlassPalette.accent)
        } dynamicIsland: { context in
            let data = context.state.glance
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    FlowBadge(data: data).padding(.leading, 4).glanceLanguage(data.lang)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(data.waterText).font(GlanceFont.callout(data.lang, .semibold)).monospacedDigit().glanceLanguage(data.lang)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 10) {
                        StrainBar(percent: data.strainPercent, due: data.dueKind != nil, lang: data.lang)
                        GlanceButtons(lang: data.lang)
                    }
                    .glanceLanguage(data.lang)
                }
            } compactLeading: {
                Image(systemName: "drop.fill").foregroundStyle(GlassPalette.accent)
            } compactTrailing: {
                Text("\(Int(data.fraction * 100))%").font(GlanceFont.footnote(data.lang, .semibold)).monospacedDigit().foregroundStyle(GlassPalette.accent)
            } minimal: {
                Image(systemName: data.isBreakOpen ? "sparkles" : "drop.fill")
                    .foregroundStyle(data.isBreakOpen ? GlassPalette.shimmer : GlassPalette.accent)
            }
            .widgetURL(GlanceConfig.waterURL)
            .keylineTint(GlassPalette.accent)
        }
    }
}

struct LockScreenGlance: View {
    let data: GlanceData

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                FlowBadge(data: data)
                Spacer()
                Text(data.waterText).font(GlanceFont.title3(data.lang, .semibold)).monospacedDigit()
            }
            StrainBar(percent: data.strainPercent, due: data.dueKind != nil, lang: data.lang)
            GlanceButtons(lang: data.lang)
        }
    }
}

struct FlowBadge: View {
    let data: GlanceData
    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(data.isBreakOpen ? GlassPalette.shimmer : GlassPalette.accent).frame(width: 8, height: 8)
            Text(data.flowTitle).font(GlanceFont.subheadline(data.lang, .semibold))
        }
        .accessibilityElement(children: .combine)
    }
}

/// Highest strain (eyes, water, wrists, neck). Amber when something is due — never red.
struct StrainBar: View {
    let percent: Int
    let due: Bool
    var lang: String = "ar"
    var body: some View {
        HStack(spacing: 8) {
            Text(GlanceText.t(.strain, lang)).font(GlanceFont.caption(lang)).foregroundStyle(.secondary)
            ProgressView(value: Double(percent) / 100)
                .tint(due ? GlassPalette.due : GlassPalette.accent)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(format: GlanceText.t(due ? .strainDueA11y : .strainA11y, lang), percent))
    }
}

struct GlanceButtons: View {
    var lang: String = "ar"
    var body: some View {
        HStack(spacing: 10) {
            Link(destination: GlanceConfig.gazeAndSipURL) {
                Label(GlanceText.t(.gazeAndSip, lang), systemImage: "eye")
                    .font(GlanceFont.footnote(lang, .semibold))
                    .frame(maxWidth: .infinity, minHeight: 36)
                    .background(.white.opacity(0.15), in: Capsule())
            }
            Button(intent: LogWaterIntent(milliliters: 250)) {
                Label(GlanceText.t(.plus250, lang), systemImage: "drop.fill")
                    .font(GlanceFont.footnote(lang, .semibold))
                    .frame(maxWidth: .infinity, minHeight: 36)
            }
            .buttonStyle(.plain)
            .background(GlassPalette.water, in: Capsule())
            .foregroundStyle(.white)
            .accessibilityLabel(GlanceText.t(.log250A11y, lang))
        }
    }
}
