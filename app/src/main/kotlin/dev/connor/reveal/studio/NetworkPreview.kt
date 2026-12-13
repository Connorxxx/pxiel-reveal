package dev.connor.reveal.studio

import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.connor.reveal.DitherProgressBar
import dev.connor.reveal.PixelRevealStyle
import dev.connor.reveal.rememberSmoothedProgress
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private val FollowTime = 90.milliseconds
private const val Tag = "RevealProgress"

private enum class Smoothing(val title: String) {
    Off("关"), Fixed("固定"), Adaptive("自适应"),
}

private data class Report(val after: Duration, val percent: Int)

private enum class Network(val title: String, vararg val reports: Report) {
    Variable(
        "波动",
        Report(200.milliseconds, 7), Report(100.milliseconds, 13),
        Report(90.milliseconds, 28), Report(260.milliseconds, 29),
        Report(1200.milliseconds, 53), Report(80.milliseconds, 76),
        Report(390.milliseconds, 87), Report(600.milliseconds, 100),
    ),
    Fast(
        "快速",
        Report(80.milliseconds, 10), Report(40.milliseconds, 32),
        Report(35.milliseconds, 74), Report(55.milliseconds, 100),
    ),
    Slow(
        "弱网",
        Report(500.milliseconds, 4), Report(650.milliseconds, 12),
        Report(800.milliseconds, 17), Report(930.milliseconds, 31),
        Report(850.milliseconds, 46), Report(700.milliseconds, 58),
        Report(900.milliseconds, 69), Report(800.milliseconds, 84),
        Report(720.milliseconds, 100),
    ),
    Stall(
        "中断",
        Report(180.milliseconds, 21), Report(220.milliseconds, 52),
        Report(3000.milliseconds, 58), Report(250.milliseconds, 82),
        Report(230.milliseconds, 100),
    ),
    Burst("突增", Report(180.milliseconds, 12), Report(950.milliseconds, 100)),
}

@Composable
internal fun NetworkPreview(
    image: ImageBitmap,
    style: PixelRevealStyle,
    refreshPolicy: @Composable (Boolean) -> Unit,
) {
    var network by rememberSaveable { mutableStateOf(Network.Variable) }
    var smoothing by rememberSaveable { mutableStateOf(Smoothing.Adaptive) }
    var replay by remember { mutableIntStateOf(0) }
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Choices("模拟", Network.entries, network, Network::title) { network = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Choices(
                "平滑", Smoothing.entries, smoothing, Smoothing::title,
                modifier = Modifier.weight(1f),
            ) { smoothing = it }
            TextButton(onClick = { replay++ }) { Text("重播") }
        }
        key(network, smoothing, replay) {
            val actual = remember { mutableFloatStateOf(0f) }
            val display = when (smoothing) {
                Smoothing.Off -> actual
                Smoothing.Fixed, Smoothing.Adaptive -> rememberSmoothedProgress(
                    progress = actual.floatValue,
                    timeConstant = FollowTime,
                    adaptive = smoothing == Smoothing.Adaptive,
                )
            }
            val moving by remember { derivedStateOf { display.floatValue != actual.floatValue } }
            refreshPolicy(moving || (smoothing == Smoothing.Off && actual.floatValue < 1f))
            LaunchedEffect(Unit) {
                for (report in network.reports) {
                    delay(report.after)
                    actual.floatValue = report.percent / 100f
                }
            }
            if (LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                ProgressDiagnostics(network, smoothing, actual, display)
            }
            ProgressRow("模拟", actual, MaterialTheme.colorScheme.onSurfaceVariant)
            ProgressRow("显示", display, MaterialTheme.colorScheme.primary)
            RevealPreview(image, style) { display.floatValue }
        }
    }
}

@Composable
private fun ProgressRow(label: String, progress: FloatState, color: Color) {
    val percent by remember(progress) { derivedStateOf { (progress.floatValue * 100).toInt() } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(48.dp))
        DitherProgressBar(progress = { progress.floatValue }, modifier = Modifier.weight(1f), filled = color)
        Text("$percent%", Modifier.width(60.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun ProgressDiagnostics(
    network: Network,
    smoothing: Smoothing,
    actual: FloatState,
    display: FloatState,
) {
    LaunchedEffect(Unit) {
        val start = SystemClock.elapsedRealtime()
        Log.d(Tag, "run=$start start profile=$network mode=$smoothing baseTau=$FollowTime")
        var lastLog = 0L
        var lastTarget = 0f
        var lastValue = 0f
        var updates = 0
        var violations = 0
        var idleSince: Long? = null
        var idleMs = 0L
        var finalReport: Long? = null
        try {
            snapshotFlow { actual.floatValue to display.floatValue }.collect { (target, value) ->
                val elapsed = SystemClock.elapsedRealtime() - start
                if (target != lastTarget) {
                    idleSince?.let { idleMs += elapsed - it }
                    idleSince = null
                    if (target == 1f) finalReport = elapsed
                }
                if (target > 0f && target < 1f && value == target) idleSince = elapsed
                if (value != lastValue) updates++
                val invalid = !value.isFinite() || value < lastValue || value > target
                if (invalid) violations++
                val event = when {
                    invalid -> "violation"
                    value == 1f -> "complete"
                    target != lastTarget -> "target"
                    value == target -> "settled"
                    elapsed - lastLog >= 100 -> "sample"
                    else -> null
                }
                if (event != null) {
                    val tail = if (value == 1f) finalReport?.let { elapsed - it } else null
                    Log.d(
                        Tag,
                        "run=$start t=$elapsed event=$event target=$target display=$value " +
                            "updates=$updates violations=$violations idleMs=$idleMs" +
                            if (tail != null) " tailMs=$tail" else "",
                    )
                    lastLog = elapsed
                }
                lastTarget = target
                lastValue = value
            }
        } finally {
            Log.d(Tag, "run=$start end target=$lastTarget display=$lastValue violations=$violations")
        }
    }
}
