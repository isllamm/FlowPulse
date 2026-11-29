package app.flowpulse.feature.connector

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.Illustration
import app.flowpulse.core.designsystem.IllustrationKind
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassShapes
import app.flowpulse.core.designsystem.WaterGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.GlassCard
import app.flowpulse.core.designsystem.component.PrimaryButton
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.component.StatusChip
import app.flowpulse.core.designsystem.component.waterGlass
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.ConnectorError
import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.ObserveConnectorStatusUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.domain.usecase.StartPairingUseCase
import app.flowpulse.core.domain.usecase.UnpairConnectorUseCase
import app.flowpulse.feature.connector.resources.Res
import app.flowpulse.feature.connector.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

internal const val DEFAULT_RELAY_URL: String = "http://localhost:8080"

public enum class SimulatedEvent { Commit, Build, MeetingStart, MeetingEnd }

@Immutable
public data class ConnectorUiState(
    val relayUrl: String = DEFAULT_RELAY_URL,
    val status: ConnectorStatus = ConnectorStatus.Disconnected,
    val isStarting: Boolean = false,
)

public sealed interface ConnectorIntent {
    public data class SetRelayUrl(val url: String) : ConnectorIntent
    public data object StartPairing : ConnectorIntent
    public data object Unpair : ConnectorIntent
    public data class Simulate(val event: SimulatedEvent) : ConnectorIntent
}

public class ConnectorStore(
    observeStatus: ObserveConnectorStatusUseCase,
    private val startPairing: StartPairingUseCase,
    private val unpair: UnpairConnectorUseCase,
    private val send: SendSignalUseCase,
    private val time: TimeSource,
) : ViewModel() {

    private val editedRelayUrl = MutableStateFlow(DEFAULT_RELAY_URL)
    private val starting = MutableStateFlow(false)

    public val state: StateFlow<ConnectorUiState> =
        combine(editedRelayUrl, observeStatus(), starting) { url, status, busy ->
            val effectiveUrl = when (status) {
                is ConnectorStatus.Paired -> status.relayUrl
                is ConnectorStatus.WaitingForLaptop -> status.relayUrl
                else -> url
            }
            ConnectorUiState(relayUrl = effectiveUrl, status = status, isStarting = busy)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectorUiState())

    public fun onIntent(intent: ConnectorIntent) {
        viewModelScope.launch {
            when (intent) {
                is ConnectorIntent.SetRelayUrl -> editedRelayUrl.value = intent.url
                ConnectorIntent.StartPairing -> {
                    starting.value = true
                    try {
                        startPairing(editedRelayUrl.value)
                    } finally {
                        starting.value = false
                    }
                }
                ConnectorIntent.Unpair -> unpair()
                is ConnectorIntent.Simulate -> {
                    val now = time.clock.now()
                    send(
                        when (intent.event) {
                            SimulatedEvent.Commit -> WorkstationSignal.BoundaryOpened(Boundary.Commit, now)
                            SimulatedEvent.Build -> WorkstationSignal.BoundaryOpened(Boundary.BuildWait, now)
                            SimulatedEvent.MeetingStart -> WorkstationSignal.MeetingStarted(now)
                            SimulatedEvent.MeetingEnd -> WorkstationSignal.MeetingEnded(now)
                        },
                    )
                }
            }
        }
    }
}

public val connectorFeatureModule: Module = module { viewModelOf(::ConnectorStore) }

@Composable
public fun ConnectorRoute(contentPadding: PaddingValues, store: ConnectorStore = koinViewModel()) {
    val state by store.state.collectAsStateWithLifecycle()
    ConnectorScreen(state, store::onIntent, contentPadding)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun ConnectorScreen(
    state: ConnectorUiState,
    onIntent: (ConnectorIntent) -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val c = WaterGlass.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal = WaterGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.m),
    ) {
        ScreenHeader(stringResource(Res.string.connect_title), stringResource(Res.string.connect_subtitle))
        Illustration(IllustrationKind.Connect, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 300.dp).fillMaxWidth())

        GlassCard(strong = true) {
            Column(verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
                Text(stringResource(Res.string.pair_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.pair_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)

                when (val s = state.status) {
                    ConnectorStatus.Disconnected, is ConnectorStatus.Error -> {
                        if (s is ConnectorStatus.Error) {
                            val errText = when (s.reason) {
                                ConnectorError.NetworkUnavailable -> stringResource(Res.string.err_network)
                                ConnectorError.PairingExpired -> stringResource(Res.string.err_expired)
                                ConnectorError.RelayRejected -> stringResource(Res.string.err_rejected)
                            }
                            Text(errText, style = MaterialTheme.typography.bodyMedium, color = c.due)
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = state.relayUrl,
                                onValueChange = { onIntent(ConnectorIntent.SetRelayUrl(it)) },
                                label = { Text(stringResource(Res.string.relay_label)) },
                                singleLine = true,
                                shape = WaterGlassShapes.button,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        PrimaryButton(
                            text = stringResource(Res.string.pair_generate),
                            onClick = { if (!state.isStarting) onIntent(ConnectorIntent.StartPairing) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is ConnectorStatus.WaitingForLaptop -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            PairingQr(s.qrPayload, Modifier.size(120.dp))
                            Column {
                                Text(stringResource(Res.string.pair_code), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(s.code, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp), color = c.textPrimary)
                                }
                                Text(stringResource(Res.string.pair_expires), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                            }
                        }
                        TerminalSnippet("$ npx flowpulse-cli pair ${s.code} --relay ${s.relayUrl}")
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(14.dp), color = c.accent, trackColor = c.track, strokeWidth = 2.dp)
                            Text(stringResource(Res.string.pair_waiting), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.weight(1f))
                            GhostButton(stringResource(Res.string.pair_cancel), { onIntent(ConnectorIntent.Unpair) })
                        }
                    }

                    is ConnectorStatus.Paired -> {
                        StatusChip(
                            text = stringResource(Res.string.paired_chip, s.tokenPreview),
                            dotColor = c.boundary,
                            textColor = c.boundary,
                        )
                        Text(stringResource(Res.string.paired_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                        TerminalSnippet("$ npx flowpulse-cli hooks install --global")
                        GhostButton(stringResource(Res.string.unpair), { onIntent(ConnectorIntent.Unpair) }, Modifier.fillMaxWidth())
                    }
                }
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
                Text(stringResource(Res.string.try_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.try_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(stringResource(Res.string.sim_commit), { onIntent(ConnectorIntent.Simulate(SimulatedEvent.Commit)) })
                    GhostButton(stringResource(Res.string.sim_build), { onIntent(ConnectorIntent.Simulate(SimulatedEvent.Build)) })
                    GhostButton(stringResource(Res.string.sim_meeting), { onIntent(ConnectorIntent.Simulate(SimulatedEvent.MeetingStart)) })
                    GhostButton(stringResource(Res.string.sim_meeting_end), { onIntent(ConnectorIntent.Simulate(SimulatedEvent.MeetingEnd)) })
                }
            }
        }
        Text(stringResource(Res.string.later_title), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(start = 4.dp))
        LaterRow(FlowPulseIcons.Connect, stringResource(Res.string.later_mac), stringResource(Res.string.later_mac_sub))
        LaterRow(FlowPulseIcons.Insights, stringResource(Res.string.later_ide), stringResource(Res.string.later_ide_sub))
        Spacer(Modifier.height(WaterGlassSpacing.xl))
    }
}

/** Terminal command always rendered left-to-right so `$` and flags stay ordered in Arabic RTL. */
@Composable
private fun TerminalSnippet(command: String) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            command,
            color = Color(0xFFBDE8F7),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().background(Color(0xE0031520), RoundedCornerShape(14.dp)).padding(12.dp),
        )
    }
}

/** Prototype "coming later" row: icon tile, title, subtitle, dimmed. */
@Composable
private fun LaterRow(icon: ImageVector, title: String, subtitle: String) {
    val c = WaterGlass.colors
    Row(
        Modifier.fillMaxWidth().alpha(0.6f).waterGlass().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.track), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(24.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
    }
}

/** Real ISO/IEC 18004 QR code encoding [payload] (relay URL + pairing code + X25519 public key). */
@Composable
private fun PairingQr(payload: String, modifier: Modifier) {
    val matrix = remember(payload) { QrEncoder.encode(payload) }
    Canvas(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(8.dp)) {
        val n = matrix.size
        val cell = size.minDimension / n
        val ink = Color(0xFF0B2533)
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (matrix[y][x]) {
                    drawRect(ink, Offset(x * cell, y * cell), Size(cell * 1.03f, cell * 1.03f))
                }
            }
        }
    }
}
