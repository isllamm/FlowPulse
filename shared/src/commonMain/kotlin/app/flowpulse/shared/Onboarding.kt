package app.flowpulse.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flowpulse.core.designsystem.Illustration
import app.flowpulse.core.designsystem.IllustrationKind
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassShapes
import app.flowpulse.core.designsystem.component.CausticBackdrop
import app.flowpulse.core.designsystem.component.PrimaryButton
import app.flowpulse.core.designsystem.component.waterGlass
import app.flowpulse.core.designsystem.formatLiters
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.shared.resources.Res
import app.flowpulse.shared.resources.*
import org.jetbrains.compose.resources.stringResource

/** First launch (prototype onboarding): what the app does + set the water goal. */
@Composable
internal fun OnboardingScreen(onDone: (Milliliters) -> Unit) {
    val c = WaterGlass.colors
    var goal by rememberSaveable { mutableIntStateOf(2_000) }
    Box(Modifier.fillMaxSize()) {
        CausticBackdrop()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Illustration(IllustrationKind.Onboarding, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 300.dp).fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(stringResource(Res.string.onb_title), color = c.textPrimary, style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp, lineHeight = 34.sp))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(Res.string.onb_body), color = c.textSecondary, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(Res.string.onb_goal_label), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Row(
                Modifier.fillMaxWidth().waterGlass(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepButton("−", stringResource(Res.string.onb_goal_less)) { goal = (goal - 250).coerceAtLeast(1_000) }
                Text(formatLiters(goal), color = c.textPrimary, style = MaterialTheme.typography.titleLarge.tabular, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                StepButton("+", stringResource(Res.string.onb_goal_more)) { goal = (goal + 250).coerceAtMost(4_000) }
            }
            Spacer(Modifier.height(18.dp))
            PrimaryButton(stringResource(Res.string.onb_start), { onDone(Milliliters(goal)) }, Modifier.fillMaxWidth())
            Text(
                stringResource(Res.string.onb_fine), color = c.textSecondary, style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, onClick: () -> Unit) {
    val c = WaterGlass.colors
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(c.glassFill).border(1.dp, c.glassRimEdge, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = c.textPrimary, style = MaterialTheme.typography.titleLarge) }
}
