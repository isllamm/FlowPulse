import Foundation
import SwiftUI

/// Text for native surfaces (Live Activity, widgets, nudges) in the app's language.
/// The widget extension runs in its own process with the phone's language, so the app
/// passes its language ("ar" / "en") along with the data. Egyptian Arabic is the default.
enum GlanceText {
    enum Key: String {
        case deepFocus, breakOpen, inMeeting, pausedUntil, dayOff, strain, gazeAndSip, plus250, startBreak
        case snooze15m, pause1h, resume, ofGoal, liter, milliliter
        case onTrack, behindPace, goalReached, remaining, addMl, undo, undoAmount
        case eyesShort, wristsShort, neckShort, sip, glass, bottle, recommendedBreak
        case strainA11y, strainDueA11y, log250A11y, waterA11y, togglePauseA11y, undoA11y
        case eyesTitle, eyesBody, waterTitle, waterBody, wristsTitle, wristsBody, neckTitle, neckBody, comboTitle, comboBody
    }

    static func t(_ key: Key, _ lang: String) -> String {
        (lang.hasPrefix("ar") ? arabic : english)[key] ?? english[key] ?? key.rawValue
    }

    static func isRTL(_ lang: String) -> Bool { lang.hasPrefix("ar") }

    private static let english: [Key: String] = [
        .deepFocus: "Deep focus", .breakOpen: "Break time", .inMeeting: "In a meeting",
        .pausedUntil: "Paused until %@", .dayOff: "Day off",
        .strain: "Strain", .gazeAndSip: "25s Gaze + Sip", .plus250: "+250 ml", .startBreak: "Start break",
        .snooze15m: "Snooze 15m", .pause1h: "Pause 1h", .resume: "Resume",
        .ofGoal: "of %@", .liter: "L", .milliliter: "ml",
        .onTrack: "On track", .behindPace: "Behind pace", .goalReached: "Goal reached",
        .remaining: "%@ left", .addMl: "+%d ml", .undo: "Undo", .undoAmount: "Undo +%d ml",
        .eyesShort: "Eyes 20s", .wristsShort: "Wrists 60s", .neckShort: "Neck 45s",
        .sip: "Sip", .glass: "Glass", .bottle: "Bottle", .recommendedBreak: "Suggested break",
        .strainA11y: "Strain %d percent", .strainDueA11y: "Strain %d percent, break due",
        .log250A11y: "Log water", .waterA11y: "Water %@",
        .togglePauseA11y: "Toggle pause break nudges", .undoA11y: "Undo last water log",
        .eyesTitle: "Rest your eyes", .eyesBody: "20 minutes on screen. Look about 6 m away for 20 seconds.",
        .waterTitle: "Time for water", .waterBody: "A glass now keeps you on pace for today.",
        .wristsTitle: "Loosen your wrists", .wristsBody: "60 seconds of gentle glides when you reach a stopping point.",
        .neckTitle: "Open your neck", .neckBody: "45 seconds: chin tucks and a chest opener.",
        .comboTitle: "25s Gaze + Sip", .comboBody: "Eyes and water are both due. One short break covers both.",
    ]

    // Light Egyptian Arabic: calm, no jokes, no emoji (same glossary as the app strings).
    private static let arabic: [Key: String] = [
        .deepFocus: "تركيز", .breakOpen: "وقت استراحة", .inMeeting: "في ميتنج",
        .pausedUntil: "متوقف لحد %@", .dayOff: "يوم إجازة",
        .strain: "الإجهاد", .gazeAndSip: "بُص واشرب 25 ث", .plus250: "+250 مل", .startBreak: "ابدأ الاستراحة",
        .snooze15m: "أجّل 15 د", .pause1h: "إيقاف ساعة", .resume: "تشغيل",
        .ofGoal: "من %@", .liter: "لتر", .milliliter: "مل",
        .onTrack: "ماشي كويس", .behindPace: "محتاج شوية مية", .goalReached: "وصلت للهدف",
        .remaining: "فاضل %@", .addMl: "+%d مل", .undo: "تراجع", .undoAmount: "تراجع +%d مل",
        .eyesShort: "العين 20 ث", .wristsShort: "الرسغ 60 ث", .neckShort: "الرقبة 45 ث",
        .sip: "بُق", .glass: "كوباية", .bottle: "إزازة", .recommendedBreak: "الاستراحة المقترحة",
        .strainA11y: "الإجهاد %d في المئة", .strainDueA11y: "الإجهاد %d في المئة، وقت استراحة",
        .log250A11y: "سجّل مية", .waterA11y: "المية %@",
        .togglePauseA11y: "إيقاف أو تشغيل التنبيهات", .undoA11y: "تراجع عن آخر مية",
        .eyesTitle: "ريّح عينيك", .eyesBody: "بقالك 20 دقيقة على الشاشة. بُص على حاجة بعيدة 20 ثانية.",
        .waterTitle: "وقت كوباية مية", .waterBody: "كوباية دلوقتي تخليك ماشي على هدف النهارده.",
        .wristsTitle: "ريّح رسغك", .wristsBody: "دقيقة حركات هادية أول ما توصل لنقطة تقف فيها.",
        .neckTitle: "فك رقبتك", .neckBody: "45 ثانية: دقنك لورا وافتح صدرك.",
        .comboTitle: "بُص واشرب في 25 ثانية", .comboBody: "عينيك محتاجة تبص بعيد، ومحتاج تشرب مية. استراحة واحدة للاتنين.",
    ]
}

/// Fonts for native surfaces (widgets, Live Activity): the same families as the app (design-guide §4).
/// Arabic uses IBM Plex Sans Arabic and English uses Space Grotesk, picked by the app language.
/// The files live in `FlowPulseWidgets/Fonts` and are listed in the widget's Info.plist (`UIAppFonts`).
/// They are copies of the app's font files: keep both sets in sync (docs/licenses/README.md).
/// `relativeTo` keeps Dynamic Type working, like the system text styles these replace.
enum GlanceFont {
    enum Weight { case light, regular, medium, semibold }

    /// PostScript name inside the font file.
    static func name(_ weight: Weight, _ lang: String) -> String {
        let family = GlanceText.isRTL(lang) ? "IBMPlexSansArabic" : "SpaceGrotesk"
        switch weight {
        case .light: return "\(family)-Light"
        case .regular: return "\(family)-Regular"
        case .medium: return "\(family)-Medium"
        case .semibold: return "\(family)-SemiBold"
        }
    }

    static func font(_ size: CGFloat, _ weight: Weight, _ lang: String, relativeTo style: Font.TextStyle) -> Font {
        .custom(name(weight, lang), size: size, relativeTo: style)
    }

    // The system text styles at their default size, in the app font.
    static func body(_ lang: String, _ weight: Weight = .regular) -> Font { font(17, weight, lang, relativeTo: .body) }
    static func headline(_ lang: String) -> Font { font(17, .semibold, lang, relativeTo: .headline) }
    static func callout(_ lang: String, _ weight: Weight = .regular) -> Font { font(16, weight, lang, relativeTo: .callout) }
    static func subheadline(_ lang: String, _ weight: Weight = .regular) -> Font { font(15, weight, lang, relativeTo: .subheadline) }
    static func footnote(_ lang: String, _ weight: Weight = .regular) -> Font { font(13, weight, lang, relativeTo: .footnote) }
    static func caption(_ lang: String, _ weight: Weight = .regular) -> Font { font(12, weight, lang, relativeTo: .caption) }
    static func title3(_ lang: String, _ weight: Weight = .regular) -> Font { font(20, weight, lang, relativeTo: .title3) }
}

extension View {
    /// Right-to-left layout, locale and the app font for the app's language.
    /// Text with no font of its own gets the app font from here.
    func glanceLanguage(_ lang: String) -> some View {
        environment(\.layoutDirection, GlanceText.isRTL(lang) ? .rightToLeft : .leftToRight)
            .environment(\.locale, Locale(identifier: lang))
            .font(GlanceFont.body(lang))
    }
}
