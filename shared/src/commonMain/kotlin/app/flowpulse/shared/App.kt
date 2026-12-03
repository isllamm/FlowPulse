package app.flowpulse.shared

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import app.flowpulse.core.designsystem.component.GlassSegmented
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.LocalAppFonts
import app.flowpulse.core.designsystem.ThemeChoice
import app.flowpulse.core.designsystem.LiquidGlass
import androidx.compose.foundation.layout.ColumnScope
import app.flowpulse.core.designsystem.component.SurfaceCard
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.LiquidGlassTheme
import app.flowpulse.core.designsystem.component.CausticBackdrop
import app.flowpulse.core.designsystem.component.DockItem
import app.flowpulse.core.designsystem.component.GlassDock
import app.flowpulse.core.designsystem.component.LocalLiquidBackdrop
import app.flowpulse.core.designsystem.component.SwitchRow
import app.flowpulse.core.designsystem.component.liquidBackdropSource
import app.flowpulse.core.designsystem.component.surface
import app.flowpulse.core.designsystem.component.rememberLiquidBackdrop
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.designsystem.AppLanguageProvider
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.feature.connector.ConnectorRoute
import app.flowpulse.feature.flowsession.FlowRoute
import app.flowpulse.feature.hydration.HydrationRoute
import app.flowpulse.feature.insights.InsightsRoute
import app.flowpulse.feature.rituals.RitualsRoute
import app.flowpulse.shared.resources.Res
import app.flowpulse.shared.resources.*
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// Type-safe routes
@Serializable internal data object FlowDest
@Serializable internal data object WaterDest
@Serializable internal data object RitualsDest
@Serializable internal data object InsightsDest
@Serializable internal data object ConnectDest

@Immutable
private data class PendingRitual(val kind: RitualKind, val trigger: Boundary?)

@Composable
/**
 * @param soundOnSilentAvailable true on Android, where break reminders can play at alarm volume.
 *   iPhone follows the silent switch for scheduled notifications, so the switch is hidden there.
 */
public fun App(soundOnSilentAvailable: Boolean = false, store: AppStore = koinViewModel()) {
    val loaded by store.appearance.collectAsStateWithLifecycle()
    val appearance = loaded ?: app.flowpulse.core.domain.model.AppearancePrefs()
    LiquidGlassTheme(
        choice = when (appearance.themeMode) { ThemeMode.System -> ThemeChoice.System; ThemeMode.Light -> ThemeChoice.Light; ThemeMode.Dark -> ThemeChoice.Dark },
        userReduceTransparency = appearance.reduceTransparency,
        userReduceMotion = appearance.reduceMotion,
        languageTag = appearance.language.tag,
    ) {
        // Egyptian Arabic by default (RTL); English as the second language.
        AppLanguageProvider(appearance.language.tag) {
            when {
                loaded == null -> CausticBackdrop() // preferences loading: calm background only
                !appearance.onboardingDone -> OnboardingScreen { goal -> store.onIntent(AppIntent.FinishOnboarding(goal)) }
                else -> AppShell(appearance, soundOnSilentAvailable, store.effects, store::onIntent)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppShell(
    appearance: app.flowpulse.core.domain.model.AppearancePrefs,
    soundOnSilentAvailable: Boolean,
    effects: kotlinx.coroutines.flow.Flow<AppEffect>,
    onIntent: (AppIntent) -> Unit,
) {
    val nav = rememberNavController()
    // The picture the dock and snackbar bend (design-guide.md §3): the water background plus the screen on top.
    // Controls inside screens float over the plain background, so they use flat glass and need no picture.
    val screenBackdrop = rememberLiquidBackdrop()
    val snackbar = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var settingsNotice by remember { mutableStateOf<String?>(null) }
    var pendingRitual by remember { mutableStateOf<PendingRitual?>(null) }
    val env = rememberResourceEnvironment()
    CollectEffects(effects) { effect ->
        settingsNotice = when (effect) {
            AppEffect.CalendarPermissionDenied -> getString(env, Res.string.calendar_denied)
            AppEffect.HealthUnavailable -> getString(env, Res.string.health_unavailable)
            AppEffect.HealthPermissionDenied -> getString(env, Res.string.health_denied)
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val selected = when {
        dest?.hasRoute(WaterDest::class) == true -> 1
        dest?.hasRoute(RitualsDest::class) == true -> 2
        dest?.hasRoute(InsightsDest::class) == true -> 3
        dest?.hasRoute(ConnectDest::class) == true -> 4
        else -> 0
    }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val content = PaddingValues(top = insets.calculateTopPadding() + 8.dp, bottom = insets.calculateBottomPadding() + 110.dp)

    fun go(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    // Links from the Lock Screen / widgets / notification
    val link by DeepLinks.pending.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(link) {
        when (val l = link) {
            is DeepLink.OpenRitual -> {
                pendingRitual = PendingRitual(l.kind, null)
                go(RitualsDest)
            }
            DeepLink.OpenWater -> go(WaterDest)
            null -> return@LaunchedEffect
        }
        DeepLinks.consume()
    }

    Box(Modifier.fillMaxSize()) {
        // Everything the dock and snackbar can see. Glass never sits inside the content it samples.
        Box(Modifier.fillMaxSize().liquidBackdropSource(screenBackdrop)) {
            CausticBackdrop()
            NavHost(nav, startDestination = FlowDest) {
                composable<FlowDest> {
                    FlowRoute(
                        content,
                        onOpenRitual = { kind, trigger ->
                            pendingRitual = PendingRitual(kind, trigger)
                            go(RitualsDest)
                        },
                        onOpenSettings = {
                            settingsNotice = null
                            showSettings = true
                        },
                    )
                }
                composable<WaterDest> { HydrationRoute(snackbar, content) }
                composable<RitualsDest> {
                    RitualsRoute(
                        snackbar = snackbar,
                        contentPadding = content,
                        autoStart = pendingRitual?.kind,
                        trigger = pendingRitual?.trigger,
                        onAutoStartConsumed = { pendingRitual = null },
                    )
                }
                composable<InsightsDest> { InsightsRoute(content) }
                composable<ConnectDest> { ConnectorRoute(content) }
            }
        }
        CompositionLocalProvider(LocalLiquidBackdrop provides screenBackdrop) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp)) {
                SnackbarHost(snackbar) { data -> GlassSnackbar(data) }
                GlassDock(
                    items = listOf(
                        DockItem(stringResource(Res.string.tab_flow), FlowPulseIcons.Flow),
                        DockItem(stringResource(Res.string.tab_water), FlowPulseIcons.Water),
                        DockItem(stringResource(Res.string.tab_rituals), FlowPulseIcons.Rituals),
                        DockItem(stringResource(Res.string.tab_insights), FlowPulseIcons.Insights),
                        DockItem(stringResource(Res.string.tab_connect), FlowPulseIcons.Connect),
                    ),
                    selected = selected,
                    onSelect = { i -> go(listOf(FlowDest, WaterDest, RitualsDest, InsightsDest, ConnectDest)[i]) },
                )
            }
        }
    }

    if (showSettings) {
        // The sheet is its own window, so it cannot sample the screen: no backdrop here. Its glass is the
        // strong, flat kind (veil plus lit rim), which also suits text-heavy content.
        ModalBottomSheet(
            onDismissRequest = {
                settingsNotice = null
                showSettings = false
            },
            containerColor = Color.Transparent,
            shape = LiquidGlassShapes.sheet,
            tonalElevation = 0.dp,
            dragHandle = null,
        ) {
            CompositionLocalProvider(LocalLiquidBackdrop provides null) {
                Column(Modifier.fillMaxWidth().background(LiquidGlass.colors.bgTop, LiquidGlassShapes.sheet)) {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 14.dp)
                            .size(40.dp, 5.dp).clip(LiquidGlassShapes.pill).background(LiquidGlass.colors.track),
                    )
                    SettingsSheet(
                        appearance = appearance,
                        soundOnSilentAvailable = soundOnSilentAvailable,
                        notice = settingsNotice,
                        onIntent = {
                            settingsNotice = null
                            onIntent(it)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassSnackbar(data: androidx.compose.material3.SnackbarData) {
    val c = LiquidGlass.colors
    Row(
        // Flat card (Phase 6.5): liquid glass is only on the tab bar.
        Modifier.fillMaxWidth().padding(bottom = 8.dp).surface(LiquidGlassShapes.card, elevation = 6.dp)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(data.visuals.message, color = c.textPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
        data.visuals.actionLabel?.let { label ->
            androidx.compose.material3.TextButton(onClick = { data.performAction() }) {
                Text(label, color = c.accent, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = LiquidGlass.colors.textSecondary, modifier = Modifier.padding(start = 4.dp))
        SurfaceCard(padding = 14.dp) { Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s), content = content) }
    }
}

@Composable
private fun SettingsSheet(
    appearance: app.flowpulse.core.domain.model.AppearancePrefs,
    soundOnSilentAvailable: Boolean,
    notice: String?,
    onIntent: (AppIntent) -> Unit,
) {
    val c = LiquidGlass.colors
    val fonts = LocalAppFonts.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = LiquidGlassSpacing.screenMargin).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        if (notice != null) {
            Text(notice, style = MaterialTheme.typography.bodyMedium, color = c.due)
        }
        SettingsGroup(stringResource(Res.string.settings_notifications)) {
            SwitchRow(stringResource(Res.string.break_nudges), stringResource(Res.string.break_nudges_sub), appearance.breakNudges, { onIntent(AppIntent.SetBreakNudges(it)) })
            if (soundOnSilentAvailable && appearance.breakNudges) {
                SwitchRow(stringResource(Res.string.sound_on_silent), stringResource(Res.string.sound_on_silent_sub), appearance.soundOnSilent, { onIntent(AppIntent.SetSoundOnSilent(it)) }, showDivider = true)
            }
            SwitchRow(stringResource(Res.string.calendar_shield), stringResource(Res.string.calendar_shield_sub), appearance.calendarShield, { onIntent(AppIntent.SetCalendarShield(it)) }, showDivider = true)
            SwitchRow(stringResource(Res.string.lock_screen), stringResource(Res.string.lock_screen_sub), appearance.lockScreenGlance, { onIntent(AppIntent.SetLockScreenGlance(it)) }, showDivider = true)
        }
        SettingsGroup(stringResource(Res.string.settings_water)) {
            SwitchRow(stringResource(Res.string.health_sync), stringResource(Res.string.health_sync_sub), appearance.healthSync, { onIntent(AppIntent.SetHealthSync(it)) })
        }
        SettingsGroup(stringResource(Res.string.appearance)) {
            GlassSegmented(
                options = listOf(
                    ThemeMode.System to stringResource(Res.string.theme_system),
                    ThemeMode.Light to stringResource(Res.string.theme_light),
                    ThemeMode.Dark to stringResource(Res.string.theme_dark),
                ),
                selected = appearance.themeMode,
                onSelect = { onIntent(AppIntent.SetTheme(it)) },
            )
            SwitchRow(stringResource(Res.string.reduce_transparency), stringResource(Res.string.reduce_transparency_sub), appearance.reduceTransparency, { onIntent(AppIntent.SetReduceTransparency(it)) })
            SwitchRow(stringResource(Res.string.reduce_motion), stringResource(Res.string.reduce_motion_sub), appearance.reduceMotion, { onIntent(AppIntent.SetReduceMotion(it)) }, showDivider = true)
        }
        SettingsGroup(stringResource(Res.string.language)) {
            GlassSegmented(
                options = listOf(
                    AppLanguage.Arabic to stringResource(Res.string.language_ar),
                    AppLanguage.English to stringResource(Res.string.language_en),
                ),
                selected = appearance.language,
                onSelect = { onIntent(AppIntent.SetLanguage(it)) },
                // Each language name shows in its own font, whatever language the app is in.
                optionFontFamily = { language -> if (language == AppLanguage.Arabic) fonts.arabic else fonts.english },
            )
        }
    }
}
