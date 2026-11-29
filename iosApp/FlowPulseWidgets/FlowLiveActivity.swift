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
                .activitySystemActionForegroundColor(GlassPalette.accent)
        } dynamicIsland: { context in
            let data = context.state.glance
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    FlowBadge(data: data).padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(data.waterText).font(.callout.weight(.semibold)).monospacedDigit()
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 10) {
                        StrainBar(percent: data.strainPercent, due: data.dueKind != nil)
                        GlanceButtons()
                    }
                }
            } compactLeading: {
                Image(systemName: "drop.fill").foregroundStyle(GlassPalette.accent)
            } compactTrailing: {
                Text("\(Int(data.fraction * 100))%").monospacedDigit().foregroundStyle(GlassPalette.accent)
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
                Text(data.waterText).font(.title3.weight(.semibold)).monospacedDigit()
            }
            StrainBar(percent: data.strainPercent, due: data.dueKind != nil)
            GlanceButtons()
        }
    }
}

struct FlowBadge: View {
    let data: GlanceData
    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(data.isBreakOpen ? GlassPalette.shimmer : GlassPalette.accent).frame(width: 8, height: 8)
            Text(data.flowTitle).font(.subheadline.weight(.semibold))
        }
        .accessibilityElement(children: .combine)
    }
}

/// Highest strain (eyes, water, wrists, neck). Amber when something is due — never red.
struct StrainBar: View {
    let percent: Int
    let due: Bool
    var body: some View {
        HStack(spacing: 8) {
            Text("Strain").font(.caption).foregroundStyle(.secondary)
            ProgressView(value: Double(percent) / 100)
                .tint(due ? GlassPalette.due : GlassPalette.accent)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(due ? "Strain \(percent) percent, break due" : "Strain \(percent) percent")
    }
}

struct GlanceButtons: View {
    var body: some View {
        HStack(spacing: 10) {
            Link(destination: GlanceConfig.gazeAndSipURL) {
                Label("25s Gaze + Sip", systemImage: "eye")
                    .font(.footnote.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 36)
                    .background(.white.opacity(0.15), in: Capsule())
            }
            Button(intent: LogWaterIntent(milliliters: 250)) {
                Label("+250 ml", systemImage: "drop.fill")
                    .font(.footnote.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 36)
            }
            .buttonStyle(.plain)
            .background(GlassPalette.water, in: Capsule())
            .foregroundStyle(.white)
            .accessibilityLabel("Log 250 milliliters of water")
        }
    }
}
