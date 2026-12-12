package dev.connor.reveal

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints

/** Reads [progress] in the layer phase. Supply observable state in 0..1, in either direction. */
fun Modifier.progressivePixelReveal(
    progress: () -> Float,
    fill: PixelFill = PixelFill.Scattered,
    colorStyle: PixelColorStyle = PixelColorStyle.FullSpectrum,
    densityScale: Float = 1f,
    palette: PixelPalette = PixelPalette.Paper,
): Modifier {
    require(densityScale.isFinite() && densityScale >= 0.25f)
    return this then RevealElement(progress, fill, colorStyle, densityScale, palette)
}

@Immutable
sealed interface PixelFill {
    data object Scattered : PixelFill
    data object Radial : PixelFill
    data object Bloom : PixelFill

    data class Scan(
        val direction: ScanDirection = ScanDirection.Down,
        val lineOpacity: Float = 0.6f,
    ) : PixelFill {
        init { require(lineOpacity in 0f..1f) }
    }
}

enum class ScanDirection { Down, Up, Right, Left }
enum class PixelColorStyle { FullSpectrum, ColorOnly }

@Immutable
data class PixelPalette(val ink: Color, val backdrop: Color) {
    init { require(ink.isSpecified && backdrop.isSpecified) }

    companion object {
        val Paper = PixelPalette(Color(0xFF1B1A19), Color(0xFFF4EFE8))
        val Studio = PixelPalette(Color(0xFF8F8C87), Color(0xFF161618))
        val Transparent = PixelPalette(Paper.ink, Color.Transparent)
    }
}

private data class RevealElement(
    val progress: () -> Float,
    val fill: PixelFill,
    val colorStyle: PixelColorStyle,
    val densityScale: Float,
    val palette: PixelPalette,
) : ModifierNodeElement<RevealNode>() {
    override fun create() = RevealNode(this)

    override fun update(node: RevealNode) {
        node.input = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "progressivePixelReveal"
        properties["fill"] = fill
        properties["colorStyle"] = colorStyle
        properties["densityScale"] = densityScale
        properties["palette"] = palette
    }
}

private class RevealNode(initial: RevealElement) : Modifier.Node(), LayoutModifierNode {
    var input by mutableStateOf(initial)
    override val shouldAutoInvalidate: Boolean get() = false

    private val shader by lazy(LazyThreadSafetyMode.NONE) { RuntimeShader(RevealSource) }
    private var configured: RevealElement? = null
    private var width = 0f
    private var height = 0f
    private var pixelDensity = 0f

    private val layer: GraphicsLayerScope.() -> Unit = {
        val params = input
        val fraction = params.progress().normalized()
        renderEffect = if (fraction >= 0.9999f || size.isEmpty()) {
            configured = null
            null
        } else {
            if (configured !== params) {
                shader.configure(params)
                configured = params
            }
            if (width != size.width || height != size.height || pixelDensity != density) {
                width = size.width
                height = size.height
                pixelDensity = density
                shader.setFloatUniform("extent", width, height)
                shader.setFloatUniform("pixelsPerDp", density)
            }
            shader.setFloatUniform("progress", fraction)
            // RenderEffect captures the current uniforms. The program lives for the node's lifetime.
            RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val child = measurable.measure(constraints)
        return layout(child.width, child.height) {
            child.placeWithLayer(0, 0, layerBlock = layer)
        }
    }
}

internal fun Float.normalized(): Float = if (isNaN()) 0f else coerceIn(0f, 1f)

private fun RuntimeShader.configure(input: RevealElement) {
    setColorUniform("ink", input.palette.ink.toArgb())
    setColorUniform("paper", input.palette.backdrop.toArgb())
    setFloatUniform("scale", input.densityScale)
    setIntUniform("colorOnly", if (input.colorStyle == PixelColorStyle.ColorOnly) 1 else 0)
    val mode = when (val fill = input.fill) {
        PixelFill.Scattered -> 0
        PixelFill.Radial -> 1
        PixelFill.Bloom -> 2
        is PixelFill.Scan -> {
            setFloatUniform("lineOpacity", fill.lineOpacity)
            when (fill.direction) {
                ScanDirection.Down -> setFloatUniform("axis", 0f, 1f)
                ScanDirection.Up -> setFloatUniform("axis", 0f, -1f)
                ScanDirection.Right -> setFloatUniform("axis", 1f, 0f)
                ScanDirection.Left -> setFloatUniform("axis", -1f, 0f)
            }
            3
        }
    }
    setIntUniform("mode", mode)
}
