package app.flowpulse.shared

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

private var koinStarted = false

/** Called from SwiftUI (iosApp/ContentView.swift). */
public fun MainViewController(): UIViewController {
    if (!koinStarted) { initKoin(); koinStarted = true }
    return ComposeUIViewController { App() }
}
