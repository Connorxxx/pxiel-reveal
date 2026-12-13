package dev.connor.reveal

import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader.TileMode
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.times
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import dev.connor.reveal.internal.Complete
import dev.connor.reveal.internal.RevealShader
import dev.connor.reveal.internal.traced
import kotlin.math.roundToInt

/**
 * Draws an Android-backed [bitmap] directly through AGSL during the reveal.
 * Read observable state inside [progress]. At completion the regular [Image] draws the bitmap.
 */
@Composable
fun PixelRevealImage(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    style: PixelRevealStyle = PixelRevealStyle.Default,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    progress: () -> Float,
) {
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = modifier then ImageElement(bitmap, alignment, contentScale, style, progress),
        alignment = alignment,
        contentScale = contentScale,
    )
}

private data class ImageElement(
    val bitmap: ImageBitmap,
    val alignment: Alignment,
    val scale: ContentScale,
    val style: PixelRevealStyle,
    val progress: () -> Float,
) : ModifierNodeElement<ImageNode>() {
    override fun create() = ImageNode(this)

    override fun update(node: ImageNode) {
        node.update(this)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pixelRevealImage"
        properties["style"] = style
    }
}

private class ImageNode(private var input: ImageElement) : Modifier.Node(), DrawModifierNode {
    private val program = RevealShader()
    private val paint by lazy(LazyThreadSafetyMode.NONE) { Paint() }
    private var binding: BitmapBinding? = null

    fun update(next: ImageElement) {
        if (input.bitmap !== next.bitmap || input.scale != next.scale || input.alignment != next.alignment) {
            unbind()
        }
        input = next
    }

    override fun ContentDrawScope.draw() {
        val fraction = input.progress().normalized()
        if (fraction >= Complete || size.isEmpty()) {
            unbind()
            drawContent()
            return
        }
        if (fraction == 0f && input.style.startsTransparent) {
            unbind()
            return
        }

        val previous = binding
        val target = previous?.takeIf { it.viewport == size && it.direction == layoutDirection }
            ?: input.placement(size, layoutDirection)
        if (target == null || target.visible.isEmpty) {
            unbind()
            return
        }
        val shader = program.prepare(input.style, size, density, fraction)
        if (target !== previous) {
            traced("Reveal/BindBitmap") {
                shader.setInputShader("content", target.sampler(input.bitmap))
                paint.shader = shader
            }
            binding = target
        }
        drawContext.canvas.drawRect(target.visible, paint)
    }

    override fun onReset() = unbind()

    override fun onDetach() = unbind()

    private fun unbind() {
        if (binding == null) return
        // The native builder retains child shaders even after the Paint stops drawing.
        program.shader.setInputShader("content", EmptyInput)
        paint.shader = null
        binding = null
    }
}

private val EmptyInput by lazy { LinearGradient(0f, 0f, 1f, 0f, 0, 0, TileMode.CLAMP) }

private class BitmapBinding(
    val viewport: Size,
    val direction: LayoutDirection,
    private val destination: Rect,
) {
    val visible = destination.intersect(0f, 0f, viewport.width, viewport.height)

    fun sampler(bitmap: ImageBitmap): BitmapShader {
        val matrix = Matrix().apply {
            setScale(destination.width / bitmap.width, destination.height / bitmap.height)
            postTranslate(destination.left, destination.top)
        }
        return BitmapShader(bitmap.asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            setLocalMatrix(matrix)
        }
    }
}

private fun ImageElement.placement(viewport: Size, direction: LayoutDirection): BitmapBinding? {
    val source = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
    // Match PainterModifier alignment and BitmapPainter's rounded destination rectangle.
    val scaled = source * scale.computeScaleFactor(source, viewport)
    val target = IntSize(scaled.width.roundToInt(), scaled.height.roundToInt())
    if (target.width <= 0 || target.height <= 0) return null
    val bounds = IntSize(viewport.width.roundToInt(), viewport.height.roundToInt())
    val offset = alignment.align(target, bounds, direction)
    val left = offset.x.toFloat()
    val top = offset.y.toFloat()
    return BitmapBinding(viewport, direction, Rect(left, top, left + target.width, top + target.height))
}
