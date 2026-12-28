package io.github.antonldev.radiodroid3.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.players.EqualizerManager
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper
import kotlin.math.roundToInt

private const val HZ_PER_KHZ = 1000
private const val HZ_PER_KHZ_F = 1000f
private const val MB_PER_DB = 100f
private const val VERTICAL_SLIDER_ROTATION = 270f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqualizerBottomSheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val eqState by EqualizerManager.state.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EqualizerHeaderRow(
                enabled = eqState.enabled,
                isAvailable = eqState.isAvailable,
                onCheckedChange = { EqualizerManager.setEnabled(context, it) }
            )

            if (!eqState.isAvailable) {
                Text(
                    text = "Start playing a station to adjust equalizer bands and bass boost.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                return@Column
            }

            if (eqState.presets.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(eqState.presets) { index, name ->
                        FilterChip(
                            selected = eqState.selectedPreset == index,
                            enabled = eqState.enabled,
                            onClick = { EqualizerManager.selectPreset(context, index) },
                            label = { Text(name) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                eqState.bands.forEach { band ->
                    EqualizerBandSlider(
                        band = band,
                        enabled = eqState.enabled,
                        modifier = Modifier.weight(1f),
                        onLevelChange = { level ->
                            EqualizerManager.setBandLevel(context, band.index, level)
                        }
                    )
                }
            }

            EqualizerBassBoostSection(
                strength = eqState.bassBoostStrength,
                enabled = eqState.enabled,
                onStrengthChange = { EqualizerManager.setBassBoost(context, it) }
            )
        }
    }
}

@Composable
private fun EqualizerBandSlider(
    band: io.github.antonldev.radiodroid3.players.EqualizerBandUi,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onLevelChange: (Short) -> Unit
) {
    val freqLabel = if (band.centerFreqHz >= HZ_PER_KHZ) {
        val khz = band.centerFreqHz / HZ_PER_KHZ_F
        if (khz == khz.toInt().toFloat()) {
            "${khz.toInt()}k"
        } else {
            String.format(Locale.getDefault(), "%.1fk", khz)
        }
    } else {
        "${band.centerFreqHz}"
    }
    val dbValue = band.levelMb / MB_PER_DB
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%+.0fdB", dbValue),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = band.levelMb.toFloat(),
                onValueChange = { onLevelChange(it.roundToInt().toShort()) },
                valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                enabled = enabled,
                modifier = Modifier
                    .requiredWidth(180.dp)
                    .height(44.dp)
                    .graphicsLayer { rotationZ = VERTICAL_SLIDER_ROTATION }
            )
        }
        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun EqualizerBassBoostSection(
    strength: Int,
    enabled: Boolean,
    onStrengthChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Bass Boost",
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = "${strength / 10}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = strength.toFloat(),
            onValueChange = { onStrengthChange(it.roundToInt()) },
            valueRange = 0f..1000f,
            enabled = enabled
        )
    }
}

@Composable
private fun EqualizerHeaderRow(
    enabled: Boolean,
    isAvailable: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.settings_equalizer),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Switch(
            checked = enabled,
            enabled = isAvailable,
            onCheckedChange = {
                HapticHelper.performToggle(view, HapticCategory.EQUALIZER, it)
                onCheckedChange(it)
            }
        )
    }
}
