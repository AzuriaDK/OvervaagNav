package dk.blitzen.overvaagnav.ui.map

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.ui.model.color
import dk.blitzen.overvaagnav.ui.model.icon
import dk.blitzen.overvaagnav.ui.theme.Background
import dk.blitzen.overvaagnav.ui.theme.InfoBlue

/** Navne på billeder i kortets stil. Én markør pr. kategori og status, så status ses direkte på kortet. */
object MarkerIds {
    fun marker(category: Category, status: PointStatus) = "marker-${category.apiValue}-${status.name}"
    const val DIRECTION = "direction-wedge"
    const val USER_HEADING = "user-heading"
}

/**
 * Tegner kortets markører som bitmaps med de samme Material-ikoner som resten af appen:
 * - Bekræftet: fyldt cirkel i kategoriens farve med hvid kant.
 * - Afventer: fyldt cirkel med stiplet grå kant.
 * - Bestridt: mørk cirkel med kategorifarvet ikon og kant (tydeligt "svagere").
 */
@Composable
fun rememberMarkerBitmaps(): Map<String, Bitmap> {
    val density = LocalDensity.current
    // rememberVectorPainter skal kaldes i komposition. Rækkefølgen er fast (enum), så det er sikkert i en løkke.
    val painters = Category.entries.associateWith { rememberVectorPainter(it.icon) }
    return remember(density) { buildMarkerBitmaps(density, painters) }
}

private fun buildMarkerBitmaps(density: Density, painters: Map<Category, VectorPainter>): Map<String, Bitmap> {
    val result = mutableMapOf<String, Bitmap>()
    val markerPx = with(density) { 38f * this.density }.toInt()
    for ((category, painter) in painters) {
        for (status in PointStatus.entries) {
            result[MarkerIds.marker(category, status)] = render(density, markerPx) {
                drawMarker(category.color, status, painter)
            }
        }
    }
    result[MarkerIds.DIRECTION] = render(density, (64 * density.density).toInt()) { drawDirectionWedge() }
    result[MarkerIds.USER_HEADING] = render(density, (44 * density.density).toInt()) { drawUserHeading() }
    return result
}

private fun render(density: Density, sizePx: Int, block: DrawScope.() -> Unit): Bitmap {
    val image = ImageBitmap(sizePx, sizePx)
    CanvasDrawScope().draw(
        density = density,
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(image),
        size = Size(sizePx.toFloat(), sizePx.toFloat()),
        block = block,
    )
    return image.asAndroidBitmap()
}

private fun DrawScope.drawMarker(color: Color, status: PointStatus, painter: VectorPainter) {
    val stroke = size.minDimension * 0.08f
    val radius = size.minDimension / 2 - stroke
    val (fill, iconTint) = when (status) {
        PointStatus.DISPUTED -> Background to color.copy(alpha = 0.8f)
        else -> color to Color.White
    }
    drawCircle(fill.copy(alpha = if (status == PointStatus.PENDING) 0.85f else 1f), radius)
    when (status) {
        PointStatus.VERIFIED -> drawCircle(Color.White, radius, style = Stroke(stroke))
        PointStatus.PENDING -> drawCircle(
            Color(0xFFADB5BD),
            radius,
            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke * 1.6f, stroke * 1.2f))),
        )
        PointStatus.DISPUTED -> drawCircle(color.copy(alpha = 0.6f), radius, style = Stroke(stroke))
    }
    val iconSize = size.minDimension * 0.55f
    val inset = (size.minDimension - iconSize) / 2
    translate(left = inset, top = inset) {
        with(painter) { draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(iconTint)) }
    }
}

/** Kile, der peger opad fra centrum. Roteres på kortet efter udstyrets retning. */
private fun DrawScope.drawDirectionWedge() {
    val c = center
    val path = Path().apply {
        moveTo(c.x, 0f)
        lineTo(c.x + size.width * 0.18f, c.y)
        lineTo(c.x - size.width * 0.18f, c.y)
        close()
    }
    drawPath(path, Color.White.copy(alpha = 0.85f))
}

/** Pil for brugerens kørselsretning, tegnet omkring positionsprikken. */
private fun DrawScope.drawUserHeading() {
    val c = center
    val path = Path().apply {
        moveTo(c.x, 0f)
        lineTo(c.x + size.width * 0.2f, size.height * 0.28f)
        lineTo(c.x - size.width * 0.2f, size.height * 0.28f)
        close()
    }
    drawPath(path, InfoBlue)
    drawCircle(Color.Transparent, 1f, Offset.Zero) // sikrer gennemsigtig baggrund
}
