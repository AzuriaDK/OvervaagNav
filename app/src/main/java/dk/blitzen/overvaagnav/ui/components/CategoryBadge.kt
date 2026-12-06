package dk.blitzen.overvaagnav.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.ui.model.color
import dk.blitzen.overvaagnav.ui.model.icon
import dk.blitzen.overvaagnav.ui.model.labelRes

/** Rundt kategorimærke: ikon i kategoriens farve på en dæmpet baggrund af samme farve. */
@Composable
fun CategoryBadge(
    category: Category,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(category.color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = stringResource(category.labelRes),
            tint = category.color,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}
