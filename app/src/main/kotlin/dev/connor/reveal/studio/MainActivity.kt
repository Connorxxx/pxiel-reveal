package dev.connor.reveal.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = StudioColors) {
                Surface(Modifier.fillMaxSize()) {
                    Studio(Modifier.safeDrawingPadding()) { playing ->
                        if (playing) RequestHighRefreshRate()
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
