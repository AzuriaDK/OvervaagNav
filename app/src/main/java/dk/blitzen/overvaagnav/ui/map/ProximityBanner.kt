package dk.blitzen.overvaagnav.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.ui.components.CategoryBadge
import dk.blitzen.overvaagnav.ui.model.color
import dk.blitzen.overvaagnav.ui.model.labelRes
import kotlin.math.roundToInt

/** Stort, tydeligt advarselsbanner øverst på kortet. Afstanden runder til 10 m. */
@Composable
fun ProximityBanner(alert: ProximityAlert, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = alert.point.category.color
    val meters = (alert.distanceMeters / 10).roundToInt() * 10
    Surface(
        onClick = onClick,
        modifier = modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(3.dp, color),
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(alert.point.category, size = 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.alert_banner_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                )
                Text(
                    stringResource(alert.point.category.labelRes),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.alert_distance, meters),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
