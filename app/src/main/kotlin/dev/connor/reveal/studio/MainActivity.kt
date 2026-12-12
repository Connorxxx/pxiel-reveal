package dev.connor.reveal.studio

import android.graphics.ImageDecoder
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = StudioColors) {
                Surface(Modifier.fillMaxSize()) {
                    Artwork { image ->
                        Studio(image, Modifier.safeDrawingPadding()) { playing ->
                            if (playing) RequestHighRefreshRate()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RequestHighRefreshRate() {
        DisposableEffect(window) {
            val previous = window.attributes.preferredRefreshRate
            window.attributes = window.attributes.apply { preferredRefreshRate = 120f }
            onDispose {
                window.attributes = window.attributes.apply { preferredRefreshRate = previous }
            }
        }
    }
}

private val StudioColors = darkColorScheme(
    primary = Color(0xFFE1FA80),
    onPrimary = Color(0xFF192006),
    surface = Color(0xFF151617),
    onSurface = Color(0xFFF4F2EA),
    onSurfaceVariant = Color(0xFFA6A7A2),
)

@Composable
private fun Artwork(content: @Composable (ImageBitmap) -> Unit) {
    val resources = LocalResources.current
    val artwork by produceState<Result<ImageBitmap>?>(null, resources) {
        value = withContext(Dispatchers.IO) {
            try {
                val source = ImageDecoder.createSource(resources, R.drawable.artwork)
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val size = info.size
                    if (size.width > 1440) decoder.setTargetSize(1440, 1440 * size.height / size.width)
                }
                Result.success(bitmap.asImageBitmap())
            } catch (failure: IOException) {
                Result.failure(failure)
            }
        }
    }
    val result = artwork ?: return
    val image = result.getOrNull()
    if (image != null) content(image) else Text("无法读取内置图片", Modifier.safeDrawingPadding())
}
