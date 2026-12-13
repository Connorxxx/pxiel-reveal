package dev.connor.reveal

import android.graphics.RenderEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import dev.connor.reveal.internal.Complete
import dev.connor.reveal.internal.RevealShader
import dev.connor.reveal.internal.traced

/** Filters the entire inner Compose layer. For a bitmap alone prefer [PixelRevealImage]. */
fun Modifier.pixelReveal(
    style: PixelRevealStyle = PixelRevealStyle.Default,
    progress: () -> Float,
): Modifier = this then RevealElement(style, progress)

private data class RevealElement(
    val style: PixelRevealStyle,
    val progress: () -> Float,
) : ModifierNodeElement<RevealNode>() {
    override fun create() = RevealNode(this)

    override fun update(node: RevealNode) {
        node.input = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pixelReveal"
        properties["style"] = style
    }
}

private class RevealNode(initial: RevealElement) : Modifier.Node(), LayoutModifierNode {
    var input by mutableStateOf(initial)
    override val shouldAutoInvalidate: Boolean get() = false
    private val program = RevealShader()

    private val layer: GraphicsLayerScope.() -> Unit = {
        val params = input
        val fraction = params.progress().normalized()
        val hidden = fraction == 0f && params.style.startsTransparent
        alpha = if (hidden) 0f else 1f
        renderEffect = if (hidden || fraction >= Complete || size.isEmpty()) {
            null
        } else {
            val shader = program.prepare(params.style, size, density, fraction)
            traced("Reveal/LayerEffect") {
                RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
            }
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val child = measurable.measure(constraints)
        return layout(child.width, child.height) {
            child.placeWithLayer(0, 0, layerBlock = layer)
        }
    }
}
