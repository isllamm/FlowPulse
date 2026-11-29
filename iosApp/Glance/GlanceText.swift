import Foundation
import SwiftUI

/// Text for native surfaces (Live Activity, widgets, nudges) in the app's language.
/// The widget extension runs in its own process with the phone's language, so the app
/// passes its language ("ar" / "en") along with the data. Egyptian Arabic is the default.
enum GlanceText {
    enum Key: String {
        case deepFocus, breakOpen, inMeeting, strain, gazeAndSip, plus250, startBreak, ofGoal, liter
        case strainA11y, strainDueA11y, log250A11y, waterA11y
        case eyesTitle, eyesBody, waterTitle, waterBody, wristsTitle, wristsBody, neckTitle, neckBody, comboTitle, comboBody
    }

    static func t(_ key: Key, _ lang: String) -> String {
        (lang.hasPrefix("ar") ? arabic : english)[key] ?? english[key] ?? key.rawValue
    }

    static func isRTL(_ lang: String) -> Bool { lang.hasPrefix("ar") }

    private static let english: [Key: String] = [
        .deepFocus: "Deep focus", .breakOpen: "Break open", .inMeeting: "In a meeting",
        .strain: "Strain", .gazeAndSip: "25s Gaze + Sip", .plus250: "+250 ml", .startBreak: "Start break",
        .ofGoal: "of %@", .liter: "L",
        .strainA11y: "Strain %d percent", .strainDueA11y: "Strain %d percent, break due",
        .log250A11y: "Log 250 milliliters of water", .waterA11y: "Water %@",
        .eyesTitle: "Rest your eyes", .eyesBody: "20 minutes on screen. Look about 6 m away for 20 seconds.",
        .waterTitle: "Time for water", .waterBody: "A glass now keeps you on pace for today.",
        .wristsTitle: "Loosen your wrists", .wristsBody: "60 seconds of gentle glides when you reach a stopping point.",
        .neckTitle: "Open your neck", .neckBody: "45 seconds: chin tucks and a chest opener.",
        .comboTitle: "25s Gaze + Sip", .comboBody: "Eyes and water are both due. One short break covers both.",
    ]

    private static let arabic: [Key: String] = [
        .deepFocus: "مركّز", .breakOpen: "وقت بريك", .inMeeting: "في ميتنج",
        .strain: "الإجهاد", .gazeAndSip: "بُص واشرب 25 ث", .plus250: "+250 مل", .startBreak: "ابدأ البريك",
        .ofGoal: "من %@", .liter: "لتر",
        .strainA11y: "الإجهاد %d في المئة", .strainDueA11y: "الإجهاد %d في المئة، وقت البريك",
        .log250A11y: "سجّل 250 مل مية", .waterA11y: "المية %@",
        .eyesTitle: "عينيك قلبت شاشة يا باشا 👀", .eyesBody: "بقالك 20 دقيقة على الشاشة. بُص على حاجة بعيدة 20 ثانية، الشباك مش هيعضّك.",
        .waterTitle: "الكوباية زعلانة منك 💧", .waterBody: "اشرب كوباية دلوقتي وصالحها، وكمان تفضل ماشي على هدفك.",
        .wristsTitle: "رسغك بيقولك كفاية 🙌", .wristsBody: "دقيقة حركات هادية أول ما توصل لنقطة تقف فيها.",
        .neckTitle: "رقبتك بقت علامة استفهام ❓", .neckBody: "45 ثانية: دقنك لورا وافتح صدرك.",
        .comboTitle: "بُص واشرب في 25 ثانية 😎", .comboBody: "عينيك عايزة تبص بعيد وجسمك عايز مية — بريك واحد يحل الاتنين.",
    ]
}

extension View {
    /// Right-to-left layout and locale for the app's language.
    func glanceLanguage(_ lang: String) -> some View {
        environment(\.layoutDirection, GlanceText.isRTL(lang) ? .rightToLeft : .leftToRight)
            .environment(\.locale, Locale(identifier: lang))
    }
}
