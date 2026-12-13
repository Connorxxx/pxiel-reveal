package dev.connor.reveal.studio

import android.graphics.Bitmap
import android.os.Trace
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.connor.reveal.PixelColorStyle
import dev.connor.reveal.PixelFill
import dev.connor.reveal.PixelPalette
import dev.connor.reveal.PixelRevealImage
import dev.connor.reveal.PixelRevealStyle
import dev.connor.reveal.ScanDirection
import dev.connor.reveal.pixelReveal
import kotlin.time.Duration.Companion.seconds

private enum class Route(val title: String) { Direct("直绘"), Layer("图层") }
private enum class Workload(val title: String) {
    Stationary("原地"), Scroll("滚动"), Mixed("混排"), Finished("完成"),
}

private val MixedStyles = listOf(
    PixelRevealStyle(fill = PixelFill.Bloom, palette = PixelPalette.Transparent),
    PixelRevealStyle(fill = PixelFill.Radial, densityScale = 0.5f),
    PixelRevealStyle(fill = PixelFill.Scan(ScanDirection.Left), colorStyle = PixelColorStyle.ColorOnly),
    PixelRevealStyle(fill = PixelFill.Scattered, palette = PixelPalette.Studio),
)

@Composable
internal fun Gallery(
    image: ImageBitmap,
    style: PixelRevealStyle,
    refreshPolicy: @Composable (Boolean) -> Unit,
) {
    var route by rememberSaveable { mutableStateOf(Route.Direct) }
    var workload by rememberSaveable { mutableStateOf(Workload.Stationary) }
    val grid = rememberLazyGridState()
    var running by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(1f) }
    val mixed = workload == Workload.Mixed
    val swatch = if (mixed) remember { transparencySwatch() } else null
    val progress = { fraction }

    refreshPolicy(running)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        try {
            grid.scrollToItem(0)
            val name = "PixelReveal/Grid/${route.name}/${workload.name}"
            Trace.beginAsyncSection(name, 0)
            try {
                grid.scroll {
                    val distance = grid.layoutInfo.viewportSize.height * 10f
                    var consumed = 0f
                    val duration = 5.seconds.inWholeMilliseconds.toInt()
                    animate(0f, 1f, animationSpec = tween(duration, easing = LinearEasing)) { value, _ ->
                        if (workload != Workload.Finished) fraction = value
                        if (workload != Workload.Stationary) {
                            consumed += scrollBy(distance * value - consumed)
                        }
                    }
                }
            } finally {
                Trace.endAsyncSection(name, 0)
            }
        } finally {
            fraction = 1f
            running = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choices(
                "路径", Route.entries, route, Route::title,
                modifier = Modifier.weight(1f),
                enabled = !running,
            ) { route = it }
            Button(onClick = { running = !running }) {
                Text(if (running) "停止" else "开始 5s")
            }
        }
        Choices("负载", Workload.entries, workload, Workload::title, enabled = !running) { workload = it }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = grid,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            userScrollEnabled = !running,
        ) {
            items(count = 1000, key = { it }, contentType = { "photo" }) { id ->
                GalleryTile(
                    id = id,
                    image = if (swatch != null && id % 5 == 0) swatch else image,
                    route = route,
                    style = style,
                    mixed = mixed,
                    progress = progress,
                )
            }
        }
    }
}

@Composable
private fun GalleryTile(
    id: Int,
    image: ImageBitmap,
    route: Route,
    style: PixelRevealStyle,
    mixed: Boolean,
    progress: () -> Float,
) {
    val cellStyle = if (mixed) MixedStyles[id % MixedStyles.size] else style
    val localProgress = {
        if (mixed) (progress() * 1.25f - (id % 6) * 0.05f).coerceIn(0f, 1f) else progress()
    }
    val alignment = when (id % 3) {
        0 -> Alignment.TopStart
        1 -> Alignment.Center
        else -> Alignment.BottomEnd
    }
    val tile = Modifier.aspectRatio(if (mixed && id % 2 == 0) 0.8f else 1f)
    val scale = if (mixed && id % 3 == 0) ContentScale.Fit else ContentScale.Crop
    when (route) {
        Route.Direct -> PixelRevealImage(
            bitmap = image,
            contentDescription = null,
            modifier = tile,
            style = cellStyle,
            alignment = alignment,
            contentScale = scale,
            progress = localProgress,
        )
        Route.Layer -> Image(
            bitmap = image,
            contentDescription = null,
            modifier = tile.pixelReveal(cellStyle, localProgress),
            alignment = alignment,
            contentScale = scale,
        )
    }
}

// An asymmetric second input makes stale bitmap bindings and incorrect alignment visible.
private fun transparencySwatch(): ImageBitmap = Bitmap.createBitmap(
    intArrayOf(
        0xFFFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0x40FFFFFF, 0,
        0xFFE1FA80.toInt(), 0xFFFF6860.toInt(), 0xFF668CFF.toInt(), 0xFF000000.toInt(),
    ),
    4,
    2,
    Bitmap.Config.ARGB_8888,
).asImageBitmap()
