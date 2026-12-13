package dev.connor.reveal.internal

import android.graphics.RuntimeShader
import android.os.Trace
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import dev.connor.reveal.PixelColorStyle
import dev.connor.reveal.PixelFill
import dev.connor.reveal.PixelRevealStyle
import dev.connor.reveal.ScanDirection

internal const val Complete = 0.9999f

/** One mutable uniform set per node. This cache never keeps a progress lambda. */
internal class RevealShader {
    val shader by lazy(LazyThreadSafetyMode.NONE) {
        traced("Reveal/Compile") { RuntimeShader(RevealSource) }
    }
    private var configured: PixelRevealStyle? = null
    private var extent = Size.Zero
    private var pixelDensity = 0f
    private var currentProgress = Float.NaN

    fun prepare(style: PixelRevealStyle, size: Size, density: Float, fraction: Float): RuntimeShader {
        if (configured != style) {
            shader.configure(style)
            configured = style
        }
        if (extent != size) {
            shader.setFloatUniform("extent", size.width, size.height)
            extent = size
        }
        if (pixelDensity != density) {
            shader.setFloatUniform("pixelsPerDp", density)
            pixelDensity = density
        }
        if (currentProgress != fraction) {
            shader.setFloatUniform("progress", fraction)
            currentProgress = fraction
        }
        return shader
    }
}

private fun RuntimeShader.configure(input: PixelRevealStyle) {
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

internal inline fun <T> traced(name: String, block: () -> T): T {
    if (!Trace.isEnabled()) return block()
    Trace.beginSection(name)
    return try {
        block()
    } finally {
        Trace.endSection()
    }
}
