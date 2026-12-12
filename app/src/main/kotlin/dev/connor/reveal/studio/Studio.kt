package dev.connor.reveal.studio

import android.os.Trace
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.connor.reveal.DitherProgressBar
import dev.connor.reveal.PixelColorStyle
import dev.connor.reveal.PixelFill
import dev.connor.reveal.PixelPalette
import dev.connor.reveal.ScanDirection
import dev.connor.reveal.progressivePixelReveal
import kotlin.time.Duration.Companion.seconds

private enum class Pattern(val title: String) {
    Scatter("散点"), Radial("扩散"), Bloom("生长"), Scan("扫描");

    fun fill(direction: ScanDirection) = when (this) {
        Scatter -> PixelFill.Scattered
        Radial -> PixelFill.Radial
        Bloom -> PixelFill.Bloom
        Scan -> PixelFill.Scan(direction)
    }
}

@Composable
internal fun Studio(
    image: ImageBitmap,
    modifier: Modifier = Modifier,
    refreshPolicy: @Composable (Boolean) -> Unit,
) {
    var pattern by rememberSaveable { mutableStateOf(Pattern.Scatter) }
    var direction by rememberSaveable { mutableStateOf(ScanDirection.Down) }
    var style by rememberSaveable { mutableStateOf(PixelColorStyle.FullSpectrum) }
    var density by rememberSaveable { mutableFloatStateOf(1f) }
    var fraction by rememberSaveable { mutableFloatStateOf(0f) }
    var playing by rememberSaveable { mutableStateOf(true) }
    val progress = { fraction }

    fun replayIfFinished() {
        if (fraction >= 1f) {
            fraction = 0f
            playing = true
        }
    }

    refreshPolicy(playing)
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val remaining = 5.seconds * (1.0 - fraction)
        val trace = "PixelReveal/${pattern.name}/${style.name}/$density"
        Trace.beginAsyncSection(trace, 0)
        try {
            animate(
                initialValue = fraction,
                targetValue = 1f,
                animationSpec = tween(remaining.inWholeMilliseconds.toInt(), easing = LinearEasing),
            ) { value, _ -> if (playing) fraction = value }
            playing = false
        } finally {
            Trace.endAsyncSection(trace, 0)
        }
    }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pixel Reveal", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                Text("STUDIO  /  01", color = MaterialTheme.colorScheme.primary,
                    fontFamily = FontFamily.Monospace, letterSpacing = 1.sp)
            }
            Image(
                bitmap = image,
                contentDescription = "像素还原效果预览",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(image.width.toFloat() / image.height)
                    .clip(RoundedCornerShape(22.dp))
                    .progressivePixelReveal(
                        progress = progress,
                        fill = pattern.fill(direction),
                        colorStyle = style,
                        palette = PixelPalette.Studio,
                        densityScale = density,
                    ),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    if (fraction >= 1f) fraction = 0f
                    playing = !playing
                }) {
                    Text(if (playing) "暂停" else if (fraction >= 1f) "重播" else "继续")
                }
                Timeline(progress, Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    playing = false
                    fraction = it
                }
                TextButton(onClick = {
                    playing = false
                    fraction = 0f
                }) { Text("归零") }
            }
            Choices("填充", Pattern.entries, pattern, Pattern::title) {
                pattern = it
                replayIfFinished()
            }
            if (pattern == Pattern.Scan) {
                Choices("方向", ScanDirection.entries, direction, {
                    when (it) {
                        ScanDirection.Down -> "向下"
                        ScanDirection.Up -> "向上"
                        ScanDirection.Right -> "向右"
                        ScanDirection.Left -> "向左"
                    }
                }) {
                    direction = it
                    replayIfFinished()
                }
            }
            Choices("色彩", PixelColorStyle.entries, style, {
                when (it) {
                    PixelColorStyle.FullSpectrum -> "黑白到彩色"
                    PixelColorStyle.ColorOnly -> "保留原色"
                }
            }) {
                style = it
                replayIfFinished()
            }
            Choices("密度", listOf(0.5f, 1f, 1.5f, 2f), density, { "$it×" }) {
                density = it
                replayIfFinished()
            }
        }
    }
}

@Composable
private fun Timeline(progress: () -> Float, modifier: Modifier, seek: (Float) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    fun seekAt(x: Float, width: Int) {
        if (width <= 0) return
        val fraction = (x / width).coerceIn(0f, 1f)
        seek(if (rtl) 1f - fraction else fraction)
    }
    DitherProgressBar(
        progress = progress,
        filled = MaterialTheme.colorScheme.primary,
        modifier = modifier.semantics {
            contentDescription = "还原进度"
            setProgress {
                seek(it.coerceIn(0f, 1f))
                true
            }
        }.pointerInput(rtl, seek) {
            detectTapGestures { seekAt(it.x, size.width) }
        }.pointerInput(rtl, seek) {
            detectHorizontalDragGestures { change, _ -> seekAt(change.position.x, size.width) }
        }.padding(vertical = 17.dp),
    )
}

@Composable
private fun <T> Choices(
    label: String,
    options: List<T>,
    selected: T,
    title: (T) -> String,
    select: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, Modifier.padding(end = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (option in options) {
            val active = option == selected
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = if (active) colors.primary else colors.surfaceContainerHigh,
            ) {
                Text(
                    text = title(option),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.selectable(
                        selected = active,
                        role = Role.RadioButton,
                        onClick = { select(option) },
                    ).padding(vertical = 15.dp),
                )
            }
        }
    }
}
