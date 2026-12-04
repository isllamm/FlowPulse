package app.flowpulse.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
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
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.GlassDivider
import app.flowpulse.core.designsystem.formatHm
import app.flowpulse.core.designsystem.formatLiters
import app.flowpulse.core.designsystem.formatVolume
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.NudgeFeedbackCounts
import app.flowpulse.core.domain.model.PauseOption
import app.flowpulse.core.domain.model.QuietWindow
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.StrainPreset
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.model.VesselPreset
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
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

/**
 * @param soundOnSilentAvailable true on Android, where break reminders can play at alarm volume.
 *   iPhone follows the silent switch for scheduled notifications, so the switch is hidden there.
 * @param isDevFlavor true only in the Android dev flavor; reveals workstation event simulator controls on Connect.
 */
@Composable
public fun App(
    soundOnSilentAvailable: Boolean = false,
    isDevFlavor: Boolean = false,
    appVersion: String = defaultAppVersion(),
    store: AppStore = koinViewModel(),
) {
    val loaded by store.appearance.collectAsStateWithLifecycle()
    val hydrationPrefs by store.hydrationPrefs.collectAsStateWithLifecycle()
    val vesselPresets by store.vesselPresets.collectAsStateWithLifecycle()
    val nudgeCounts by store.nudgeCounts.collectAsStateWithLifecycle()
    val appearance = loaded ?: app.flowpulse.core.domain.model.AppearancePrefs()
    var showHealthRationale by rememberSaveable { mutableStateOf(false) }
    val pendingLink by DeepLinks.pending.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(pendingLink) {
        if (pendingLink == DeepLink.HealthRationale) {
            showHealthRationale = true
            DeepLinks.consume()
        }
    }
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
                !appearance.onboardingDone -> OnboardingScreen(appearance.language) { goal, workDays, workStart, workEnd ->
                    store.onIntent(AppIntent.FinishOnboarding(goal, workDays, workStart, workEnd))
                }
                else -> AppShell(
                    appearance = appearance,
                    hydrationPrefs = hydrationPrefs,
                    vesselPresets = vesselPresets,
                    nudgeCounts = nudgeCounts,
                    soundOnSilentAvailable = soundOnSilentAvailable,
                    isDevFlavor = isDevFlavor,
                    appVersion = appVersion,
                    effects = store.effects,
                    onIntent = store::onIntent,
                    onOpenHealthRationale = { showHealthRationale = true },
                )
            }
            if (showHealthRationale) {
                HealthRationaleDialog(onDismiss = { showHealthRationale = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppShell(
    appearance: app.flowpulse.core.domain.model.AppearancePrefs,
    hydrationPrefs: HydrationPrefs,
    vesselPresets: List<VesselPreset>,
    nudgeCounts: NudgeFeedbackCounts,
    soundOnSilentAvailable: Boolean,
    isDevFlavor: Boolean,
    appVersion: String,
    effects: kotlinx.coroutines.flow.Flow<AppEffect>,
    onIntent: (AppIntent) -> Unit,
    onOpenHealthRationale: () -> Unit,
) {
    val nav = rememberNavController()
    // The picture the dock and snackbar bend (design-guide.md §3): the water background plus the screen on top.
    // Controls inside screens float over the plain background, so they use flat glass and need no picture.
    val screenBackdrop = rememberLiquidBackdrop()
    val snackbar = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showFontLicenses by rememberSaveable { mutableStateOf(false) }
    var settingsNotice by remember { mutableStateOf<String?>(null) }
    var pendingRitual by remember { mutableStateOf<PendingRitual?>(null) }
    var ritualPlayerActive by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val noMailMessage = stringResource(Res.string.feedback_no_mail)
    val env = rememberResourceEnvironment()
    CollectEffects(effects) { effect ->
        settingsNotice = when (effect) {
            AppEffect.CalendarPermissionDenied -> getString(env, Res.string.calendar_denied)
            AppEffect.HealthUnavailable -> getString(env, Res.string.health_unavailable)
            AppEffect.HealthPermissionDenied -> getString(env, Res.string.health_denied)
            AppEffect.NotificationPermissionDenied -> getString(env, Res.string.notifications_denied)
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
            DeepLink.HealthRationale, null -> return@LaunchedEffect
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
                        onPlayerActiveChange = { ritualPlayerActive = it },
                    )
                }
                composable<InsightsDest> { InsightsRoute(content) }
                composable<ConnectDest> { ConnectorRoute(content, showSimulator = isDevFlavor) }
            }
        }
        CompositionLocalProvider(LocalLiquidBackdrop provides screenBackdrop) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp)) {
                SnackbarHost(snackbar) { data -> GlassSnackbar(data) }
                AnimatedVisibility(!ritualPlayerActive, enter = fadeIn(), exit = fadeOut()) {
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
                        hydrationPrefs = hydrationPrefs,
                        vesselPresets = vesselPresets,
                        nudgeCounts = nudgeCounts,
                        appVersion = appVersion,
                        soundOnSilentAvailable = soundOnSilentAvailable,
                        notice = settingsNotice,
                        onIntent = {
                            settingsNotice = null
                            onIntent(it)
                        },
                        onSendFeedback = { includeCounts ->
                            val uri = buildFeedbackMailtoUri(
                                appVersion = appVersion,
                                osSummary = platformOsSummary(),
                                includeCounts = includeCounts,
                                counts = nudgeCounts,
                            )
                            val opened = runCatching { uriHandler.openUri(uri) }.isSuccess
                            if (!opened) settingsNotice = noMailMessage
                        },
                        onOpenFontLicenses = { showFontLicenses = true },
                        onOpenHealthRationale = onOpenHealthRationale,
                    )
                }
            }
        }
    }

    if (showFontLicenses) {
        FontLicensesDialog(onDismiss = { showFontLicenses = false })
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
    hydrationPrefs: HydrationPrefs,
    vesselPresets: List<VesselPreset>,
    nudgeCounts: NudgeFeedbackCounts,
    appVersion: String,
    soundOnSilentAvailable: Boolean,
    notice: String?,
    onIntent: (AppIntent) -> Unit,
    onSendFeedback: (includeCounts: Boolean) -> Unit,
    onOpenFontLicenses: () -> Unit,
    onOpenHealthRationale: () -> Unit,
) {
    val c = LiquidGlass.colors
    val fonts = LocalAppFonts.current
    var includeFeedbackCounts by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = LiquidGlassSpacing.screenMargin).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        if (notice != null) {
            Text(notice, style = MaterialTheme.typography.bodyMedium, color = c.due)
        }
        SettingsGroup(stringResource(Res.string.settings_my_day)) {
            Text(stringResource(Res.string.work_days_label), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            WorkDayChips(
                selected = hydrationPrefs.workDays,
                onToggle = { onIntent(AppIntent.ToggleWorkDay(it)) },
            )
            GlassDivider()
            val startMin = hydrationPrefs.workStart.hour * 60 + hydrationPrefs.workStart.minute
            val endMin = hydrationPrefs.workEnd.hour * 60 + hydrationPrefs.workEnd.minute
            TimeStepperRow(
                label = stringResource(Res.string.work_start_label),
                time = hydrationPrefs.workStart,
                onMinus = {
                    val m = (startMin - 30).coerceAtLeast(5 * 60)
                    onIntent(AppIntent.SetWorkHours(LocalTime(m / 60, m % 60), hydrationPrefs.workEnd))
                },
                onPlus = {
                    val m = (startMin + 30).coerceAtMost(endMin - 60)
                    if (m < endMin) onIntent(AppIntent.SetWorkHours(LocalTime(m / 60, m % 60), hydrationPrefs.workEnd))
                },
            )
            TimeStepperRow(
                label = stringResource(Res.string.work_end_label),
                time = hydrationPrefs.workEnd,
                onMinus = {
                    val m = (endMin - 30).coerceAtLeast(startMin + 60)
                    if (m > startMin) onIntent(AppIntent.SetWorkHours(hydrationPrefs.workStart, LocalTime(m / 60, m % 60)))
                },
                onPlus = {
                    val m = (endMin + 30).coerceAtMost(23 * 60 + 30)
                    onIntent(AppIntent.SetWorkHours(hydrationPrefs.workStart, LocalTime(m / 60, m % 60)))
                },
            )
            GlassDivider()
            val bedMin = hydrationPrefs.bedtime.hour * 60 + hydrationPrefs.bedtime.minute
            TimeStepperRow(
                label = stringResource(Res.string.bedtime_label),
                time = hydrationPrefs.bedtime,
                onMinus = {
                    val m = ((bedMin - 30) + 24 * 60) % (24 * 60)
                    onIntent(AppIntent.SetBedtime(LocalTime(m / 60, m % 60)))
                },
                onPlus = {
                    val m = (bedMin + 30) % (24 * 60)
                    onIntent(AppIntent.SetBedtime(LocalTime(m / 60, m % 60)))
                },
            )
            GlassDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.daily_goal_label), color = c.textPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                StepButton("−", stringResource(Res.string.onb_goal_less)) {
                    onIntent(AppIntent.SetDailyGoal(Milliliters((hydrationPrefs.dailyGoal.value - 250).coerceAtLeast(1_000))))
                }
                Text(
                    formatLiters(hydrationPrefs.dailyGoal.value),
                    color = c.textPrimary,
                    style = MaterialTheme.typography.titleMedium.tabular,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                StepButton("+", stringResource(Res.string.onb_goal_more)) {
                    onIntent(AppIntent.SetDailyGoal(Milliliters((hydrationPrefs.dailyGoal.value + 250).coerceAtMost(4_000))))
                }
            }
            SwitchRow(stringResource(Res.string.bundle_eye_breaks), stringResource(Res.string.bundle_eye_breaks_sub), hydrationPrefs.bundleWithEyeBreaks, { onIntent(AppIntent.SetBundleWithEyeBreaks(it)) }, showDivider = true)
            SwitchRow(stringResource(Res.string.evening_wind_down), stringResource(Res.string.evening_wind_down_sub), hydrationPrefs.eveningWindDown, { onIntent(AppIntent.SetEveningWindDown(it)) }, showDivider = true)
            GlassDivider()
            Text(stringResource(Res.string.strain_pace_label), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            GlassSegmented(
                options = listOf(
                    StrainPreset.Gentle to stringResource(Res.string.strain_gentle),
                    StrainPreset.Default to stringResource(Res.string.strain_default),
                    StrainPreset.Strict to stringResource(Res.string.strain_strict),
                ),
                selected = hydrationPrefs.strainPreset,
                onSelect = { onIntent(AppIntent.SetStrainPreset(it)) },
            )
            val s = hydrationPrefs.strainPreset.settings
            Text(
                stringResource(
                    Res.string.strain_pace_summary,
                    s.eyeInterval.inWholeMinutes.toInt(),
                    s.neckInterval.inWholeMinutes.toInt(),
                    s.waterInterval.inWholeMinutes.toInt(),
                    s.wristInterval.inWholeMinutes.toInt(),
                ),
                style = MaterialTheme.typography.labelMedium.tabular,
                color = c.textSecondary,
            )
            GlassDivider()
            Text(stringResource(Res.string.vessel_sizes_label), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            vesselPresets.forEach { preset ->
                val vLabel = when (preset.id) {
                    VesselPreset.ID_SIP -> stringResource(Res.string.vessel_sip_label)
                    VesselPreset.ID_GLASS -> stringResource(Res.string.vessel_glass_label)
                    else -> stringResource(Res.string.vessel_bottle_label)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(vLabel, color = c.textPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    StepButton("−", vLabel) {
                        onIntent(AppIntent.SetVesselVolume(preset.id, Milliliters((preset.amount.value - 25).coerceAtLeast(25))))
                    }
                    Text(
                        formatVolume(preset.amount.value),
                        color = c.textPrimary,
                        style = MaterialTheme.typography.titleMedium.tabular,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                    StepButton("+", vLabel) {
                        onIntent(AppIntent.SetVesselVolume(preset.id, Milliliters((preset.amount.value + 25).coerceAtMost(2_000))))
                    }
                }
            }
        }
        SettingsGroup(stringResource(Res.string.settings_notifications)) {
            SwitchRow(stringResource(Res.string.break_nudges), stringResource(Res.string.break_nudges_sub), appearance.breakNudges, { onIntent(AppIntent.SetBreakNudges(it)) })
            if (soundOnSilentAvailable && appearance.breakNudges) {
                SwitchRow(stringResource(Res.string.sound_on_silent), stringResource(Res.string.sound_on_silent_sub), appearance.soundOnSilent, { onIntent(AppIntent.SetSoundOnSilent(it)) }, showDivider = true)
            }
            SwitchRow(stringResource(Res.string.calendar_shield), stringResource(Res.string.calendar_shield_sub), appearance.calendarShield, { onIntent(AppIntent.SetCalendarShield(it)) }, showDivider = true)
            SwitchRow(stringResource(Res.string.lock_screen), stringResource(Res.string.lock_screen_sub), appearance.lockScreenGlance, { onIntent(AppIntent.SetLockScreenGlance(it)) }, showDivider = true)
            GlassDivider()
            val nowMs = Clock.System.now().toEpochMilliseconds()
            val activePause = hydrationPrefs.pausedUntilEpochMs?.takeIf { it > nowMs }
            if (activePause != null) {
                val until = Instant.fromEpochMilliseconds(activePause).toLocalDateTime(TimeZone.currentSystemDefault()).time
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(Res.string.paused_until_label, formatHm(until.hour, until.minute)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(stringResource(Res.string.resume_label), { onIntent(AppIntent.PauseNudges(null)) })
                }
            } else {
                Text(stringResource(Res.string.pause_nudges_label), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GhostButton(stringResource(Res.string.pause_1h_label), { onIntent(AppIntent.PauseNudges(PauseOption.OneHour)) }, Modifier.weight(1f))
                    GhostButton(stringResource(Res.string.pause_2h_label), { onIntent(AppIntent.PauseNudges(PauseOption.TwoHours)) }, Modifier.weight(1f))
                    GhostButton(stringResource(Res.string.pause_today_label), { onIntent(AppIntent.PauseNudges(PauseOption.RestOfToday)) }, Modifier.weight(1f))
                }
            }
            GlassDivider()
            val dayOff = hydrationPrefs.dayOffUntil
            Text(
                if (dayOff != null) stringResource(Res.string.days_off_active, dayOff.toString())
                else stringResource(Res.string.days_off_label),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (dayOff != null) {
                    GhostButton(stringResource(Res.string.days_off_clear), { onIntent(AppIntent.SetDayOffUntil(null)) }, Modifier.fillMaxWidth())
                } else {
                    GhostButton(stringResource(Res.string.days_off_today), { onIntent(AppIntent.SetDaysOff(1)) }, Modifier.weight(1f))
                    GhostButton(stringResource(Res.string.days_off_3d), { onIntent(AppIntent.SetDaysOff(3)) }, Modifier.weight(1f))
                    GhostButton(stringResource(Res.string.days_off_7d), { onIntent(AppIntent.SetDaysOff(7)) }, Modifier.weight(1f))
                }
            }
            val quiet = hydrationPrefs.quietWindow
            SwitchRow(
                title = stringResource(Res.string.quiet_hours_label),
                subtitle = stringResource(Res.string.quiet_hours_sub),
                checked = quiet != null,
                onChange = { on -> onIntent(AppIntent.SetQuietWindow(if (on) QuietWindow() else null)) },
                showDivider = true,
            )
            if (quiet != null) {
                val qStartMin = quiet.start.hour * 60 + quiet.start.minute
                val qEndMin = quiet.end.hour * 60 + quiet.end.minute
                TimeStepperRow(
                    label = stringResource(Res.string.work_start_label),
                    time = quiet.start,
                    onMinus = {
                        val m = (qStartMin - 30).coerceAtLeast(6 * 60)
                        onIntent(AppIntent.SetQuietWindow(QuietWindow(LocalTime(m / 60, m % 60), quiet.end)))
                    },
                    onPlus = {
                        val m = (qStartMin + 30).coerceAtMost(qEndMin - 30)
                        if (m < qEndMin) onIntent(AppIntent.SetQuietWindow(QuietWindow(LocalTime(m / 60, m % 60), quiet.end)))
                    },
                )
                TimeStepperRow(
                    label = stringResource(Res.string.work_end_label),
                    time = quiet.end,
                    onMinus = {
                        val m = (qEndMin - 30).coerceAtLeast(qStartMin + 30)
                        if (m > qStartMin) onIntent(AppIntent.SetQuietWindow(QuietWindow(quiet.start, LocalTime(m / 60, m % 60))))
                    },
                    onPlus = {
                        val m = (qEndMin + 30).coerceAtMost(23 * 60)
                        onIntent(AppIntent.SetQuietWindow(QuietWindow(quiet.start, LocalTime(m / 60, m % 60))))
                    },
                )
            }
        }
        SettingsGroup(stringResource(Res.string.settings_water)) {
            SwitchRow(stringResource(Res.string.health_sync), stringResource(Res.string.health_sync_sub), appearance.healthSync, { onIntent(AppIntent.SetHealthSync(it)) })
            GlassDivider()
            GhostButton(stringResource(Res.string.health_rationale_open), onOpenHealthRationale, Modifier.fillMaxWidth())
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
        SettingsGroup(stringResource(Res.string.settings_about)) {
            Text(
                stringResource(Res.string.about_version, appVersion),
                style = MaterialTheme.typography.titleMedium.tabular,
                color = c.textPrimary,
            )
            Text(
                stringResource(Res.string.about_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
            SwitchRow(
                title = stringResource(Res.string.feedback_include_counts),
                subtitle = stringResource(Res.string.feedback_counts_sub, nudgeCounts.shown, nudgeCounts.actedOn),
                checked = includeFeedbackCounts,
                onChange = { includeFeedbackCounts = it },
                showDivider = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GhostButton(
                    stringResource(Res.string.feedback_send),
                    { onSendFeedback(includeFeedbackCounts) },
                    Modifier.weight(1f),
                )
                GhostButton(
                    stringResource(Res.string.font_licenses_label),
                    onOpenFontLicenses,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FontLicensesDialog(onDismiss: () -> Unit) {
    val c = LiquidGlass.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        title = { Text(stringResource(Res.string.font_licenses_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FontLicenses.notices.forEach { (name, notice) ->
                    Text(name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(notice, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                GlassDivider()
                Text(FontLicenses.SIL_OFL_1_1, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_close), color = c.accent)
            }
        },
    )
}

@Composable
private fun HealthRationaleDialog(onDismiss: () -> Unit) {
    val c = LiquidGlass.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        title = { Text(stringResource(Res.string.health_rationale_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Text(
                stringResource(Res.string.health_rationale_body),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_close), color = c.accent)
            }
        },
    )
}
