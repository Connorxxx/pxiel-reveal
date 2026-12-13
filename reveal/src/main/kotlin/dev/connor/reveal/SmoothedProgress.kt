package dev.connor.reveal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.flow.first
import kotlin.math.expm1
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private val NominalInterval = 400.milliseconds
private val StallInterval = 1_000.milliseconds
private val BaseFinish = 150.milliseconds
private val ExtraFinish = 60.milliseconds
private const val SnapGap = 0.001

/**
 * Follows reported transfer progress without extrapolation. The first value is shown immediately.
 * [adaptive] adjusts the baseline [timeConstant] to the observed report cadence and uses a bounded
 * finish at 100%. Disable it for fixed exponential tracking, including the final report.
 * Corrections below the displayed value snap down. Scope each new transfer with key(transferId).
 * This is visual state only. Use the actual transfer result for completion.
 */
@Composable
fun rememberSmoothedProgress(
    progress: Float,
    timeConstant: Duration = 90.milliseconds,
    adaptive: Boolean = true,
): FloatState {
    require(timeConstant.isFinite() && timeConstant.isPositive())
    val target by rememberUpdatedState(progress.normalized())
    val display = remember { mutableFloatStateOf(target) }

    LaunchedEffect(timeConstant, adaptive) {
        val motion = coroutineContext[MotionDurationScale]
        val follower = ProgressFollower(display.floatValue, timeConstant, adaptive)
        while (true) {
            snapshotFlow { target }.first { it != display.floatValue }
            do {
                val now = withFrameNanos { it }
                display.floatValue = follower.advance(target, now, motion?.scaleFactor ?: 1f)
            } while (display.floatValue != target)
        }
    }
    return display
}

private class ProgressFollower(initial: Float, baseline: Duration, private val adaptive: Boolean) {
    private val baseNanos = baseline.inWholeNanoseconds.toDouble()
    private var value = initial.toDouble()
    private var goal = initial
    private var previousFrame = Long.MIN_VALUE
    private var previousReport = Long.MIN_VALUE
    private var cadence = 1.0
    private var finishGap = 0.0
    private var finishNanos = 0.0
    private var finishFraction = 0.0

    fun advance(target: Float, now: Long, scale: Float): Float {
        // No time accrues while the frame loop is asleep or before a new finish segment.
        val idle = value == goal.toDouble()
        val changed = goal != target
        if (changed) {
            if (adaptive) retarget(target, now)
            goal = target
        }
        val finishing = adaptive && goal == 1f
        val elapsed = when {
            idle || scale <= 0f || (changed && finishing) -> 0.0
            else -> (now - previousFrame) / scale.toDouble()
        }
        previousFrame = now
        val next = when {
            scale <= 0f || goal <= value -> goal.toDouble()
            finishing -> finish(elapsed)
            else -> value + (goal - value) * -expm1(-elapsed / (baseNanos * cadence))
        }
        value = if (goal - next <= SnapGap) goal.toDouble() else next
        return value.toFloat()
    }

    private fun retarget(target: Float, now: Long) {
        if (target == 1f) {
            finishGap = 1.0 - value
            val duration = (BaseFinish + ExtraFinish * finishGap) * minOf(1.0, finishGap / 0.1)
            finishNanos = duration.inWholeNanoseconds.toDouble()
            finishFraction = 0.0
            return
        }
        if (target < goal || previousReport == Long.MIN_VALUE ||
            now - previousReport >= StallInterval.inWholeNanoseconds
        ) {
            cadence = 1.0
        } else {
            val interval = (now - previousReport).toDouble() / NominalInterval.inWholeNanoseconds
            cadence = (cadence + interval.coerceIn(0.6, 2.1)) * 0.5
        }
        previousReport = now
    }

    private fun finish(elapsedNanos: Double): Double {
        finishFraction = minOf(1.0, finishFraction + elapsedNanos / finishNanos)
        val remaining = 1.0 - finishFraction
        return 1.0 - finishGap * remaining * remaining
    }
}
