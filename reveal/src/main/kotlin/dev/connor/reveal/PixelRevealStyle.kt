package dev.connor.reveal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified

/** Static reveal parameters. Progress belongs to the caller and is read during rendering. */
@Immutable
data class PixelRevealStyle(
    val fill: PixelFill = PixelFill.Scattered,
    val colorStyle: PixelColorStyle = PixelColorStyle.FullSpectrum,
    val densityScale: Float = 1f,
    val palette: PixelPalette = PixelPalette.Paper,
) {
    init { require(densityScale.isFinite() && densityScale >= 0.25f) }

    internal val startsTransparent: Boolean
        get() = fill !is PixelFill.Scan && palette.backdrop.alpha == 0f

    companion object {
        val Default = PixelRevealStyle()
    }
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

internal fun Float.normalized(): Float = if (isNaN()) 0f else coerceIn(0f, 1f)
