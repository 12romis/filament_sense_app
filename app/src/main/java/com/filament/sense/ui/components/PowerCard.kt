package com.filament.sense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filament.sense.domain.model.PowerMath
import com.filament.sense.domain.model.PowerStatus

/** Home card for the power station (F8); turns amber-ish (tertiary) during an outage. */
@Composable
fun PowerCard(status: PowerStatus, modifier: Modifier = Modifier) {
    val outage = status.onBattery
    val container = if (outage) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val onContainer = if (outage) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    val muted = onContainer.copy(alpha = 0.75f)
    // Right side: the one number that matters now (time left, charging power, load or grid voltage).
    val runtime = status.runtimeMinutes
    val (value, caption) = when {
        outage && runtime != null -> "≈ ${PowerMath.formatDuration(runtime * 60_000L)}" to "вистачить заряду"
        outage -> "${status.outWatts} Вт" to "навантаження"
        status.charging -> "+${status.inWatts} Вт" to "заряджання"
        status.outWatts > 0 -> "${status.outWatts} Вт" to "навантаження"
        status.gridPresent -> "%.0f В".format(status.gridVolts) to "напруга мережі"
        else -> "—" to "мережі немає"
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (outage) "🔋" else "⚡", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${status.socPercent} %",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer,
                )
                Text(
                    when {
                        !status.fresh -> "дані застарілі"
                        outage -> "від батареї"
                        status.gridPresent -> "від мережі"
                        else -> "мережі немає"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = onContainer)
                Text(caption, style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { status.socPercent / 100f },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = onContainer.copy(alpha = 0.2f),
            drawStopIndicator = {},
        )
    }
}
