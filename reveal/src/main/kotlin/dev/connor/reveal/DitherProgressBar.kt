package dev.connor.reveal

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Four rows of ordered dots. Follows layout direction and exposes a determinate range. */
@Composable
fun DitherProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    filled: Color = PixelPalette.Paper.ink,
    empty: Color = filled.copy(alpha = 0.16f),
) {
    Spacer(
        modifier.fillMaxWidth().height(15.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress().normalized(), 0f..1f) }
            .drawWithCache {
                val pitch = minOf(4.dp.toPx(), size.height / 3.75f, size.width)
                val columns = if (pitch > 0f) ((size.width / pitch) + 0.25f).toInt() else 0
                val left = (size.width - (columns - 0.25f) * pitch) / 2f
                val top = (size.height - 3.75f * pitch) / 2f
                val cells = Array(columns * 4) { index ->
                    val col = if (layoutDirection == LayoutDirection.Ltr) index / 4 else columns - 1 - index / 4
                    val x = left + col * pitch
                    val y = top + index % 4 * pitch
                    Rect(x, y, x + pitch * 0.75f, y + pitch * 0.75f)
                }
                val active = Path()
                val inactive = Path()
                onDrawBehind {
                    val fraction = progress().normalized()
                    active.rewind()
                    inactive.rewind()
                    for (index in cells.indices) {
                        val col = index / 4
                        val threshold = (Bayer4[(index % 4) * 4 + col % 4] + 0.5f) / 16f
                        val density = (fraction * columns - col - 0.5f) / 8f + 0.5f
                        val on = fraction >= 1f || (fraction > 0f && density > threshold)
                        if (on) active.addRect(cells[index]) else inactive.addRect(cells[index])
                    }
                    drawPath(inactive, empty)
                    drawPath(active, filled)
                }
            },
    )
}

private val Bayer4 = intArrayOf(
    0, 8, 2, 10,
    12, 4, 14, 6,
    3, 11, 1, 9,
    15, 7, 13, 5,
)
