package app.flowpulse.feature.connector

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.designsystem.Illustration
import app.flowpulse.core.designsystem.IllustrationKind
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.GlassCard
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.feature.connector.resources.Res
import app.flowpulse.feature.connector.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

public enum class SimulatedEvent { Commit, Build, MeetingStart, MeetingEnd }

public sealed interface ConnectorIntent {
    public data class Simulate(val event: SimulatedEvent) : ConnectorIntent
}

/** Phase 5 adds pairing + relay. For now it lets you send the same events the CLI will send. */
public class ConnectorStore(private val send: SendSignalUseCase, private val time: TimeSource) : ViewModel() {
    public val pairingCode: String = "7Q4K-29MX" // TODO(phase 5): generated per pairing session

    public fun onIntent(intent: ConnectorIntent) {
        viewModelScope.launch {
            val now = time.clock.now()
            when (intent) {
                is ConnectorIntent.Simulate -> send(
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

public val connectorFeatureModule: Module = module { viewModelOf(::ConnectorStore) }

@Composable
public fun ConnectorRoute(contentPadding: PaddingValues, store: ConnectorStore = koinViewModel()) {
    ConnectorScreen(store.pairingCode, store::onIntent, contentPadding)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun ConnectorScreen(code: String, onIntent: (ConnectorIntent) -> Unit, contentPadding: PaddingValues = PaddingValues()) {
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
                Text(stringResource(Res.string.pair_code), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                Text(code, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace), color = c.textPrimary)
                Text(
                    "$ npx flowpulse-cli pair $code",
                    color = Color(0xFFBDE8F7), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().background(Color(0xE0031520), RoundedCornerShape(14.dp)).padding(12.dp),
                )
                Text(stringResource(Res.string.pair_waiting), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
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
        GlassCard {
            Column {
                Text(stringResource(Res.string.later_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text("• " + stringResource(Res.string.later_mac), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Text("• " + stringResource(Res.string.later_ide), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(WaterGlassSpacing.xl))
    }
}
