package dev.connor.reveal.studio

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.roundToInt

@Composable
internal fun ArtworkPicker(content: @Composable (Uri?, ImageBitmap) -> Unit) {
    val context = LocalContext.current.applicationContext
    var displayed by rememberSaveable { mutableStateOf<Uri?>(null) }
    var requested by rememberSaveable { mutableStateOf<Uri?>(null) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            error = null
            requested = uri
        }
    }

    val source = requested
    LaunchedEffect(source) {
        if (image != null && displayed == source) return@LaunchedEffect
        val decoded = decodeArtwork(context, source)
        if (source != requested) return@LaunchedEffect
        if (decoded != null) {
            image = decoded
            displayed = source
        } else {
            error = if (source == null) "无法读取内置图片" else "无法读取所选图片，请重新选图"
            if (source == displayed) displayed = null
            requested = displayed
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Pixel Reveal", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        if (displayed != null) {
            TextButton(onClick = {
                error = null
                requested = null
            }) { Text("内置图") }
        }
        TextButton(onClick = {
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }) { Text("选图") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (source != displayed || (image == null && error == null)) {
        Text("正在读取图片…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    image?.let { content(displayed, it) }
}

private const val MaxImageEdge = 1440

private suspend fun decodeArtwork(context: Context, uri: Uri?): ImageBitmap? =
    withContext(Dispatchers.IO) {
        try {
            val source = if (uri == null) {
                ImageDecoder.createSource(context.resources, R.drawable.artwork)
            } else {
                ImageDecoder.createSource(context.contentResolver, uri)
            }
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val size = info.size
                val longest = maxOf(size.width, size.height)
                if (longest > MaxImageEdge) {
                    val scale = MaxImageEdge.toDouble() / longest
                    decoder.setTargetSize(
                        (size.width * scale).roundToInt().coerceAtLeast(1),
                        (size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }.asImageBitmap()
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }
