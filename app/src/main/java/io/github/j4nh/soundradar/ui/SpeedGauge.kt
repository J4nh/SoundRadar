package io.github.j4nh.soundradar.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.j4nh.soundradar.Status
import io.github.j4nh.soundradar.dsp.Measurement
import io.github.j4nh.soundradar.ui.theme.Accent
import io.github.j4nh.soundradar.ui.theme.CapsLabelStyle
import io.github.j4nh.soundradar.ui.theme.SpeedNumberStyle
import io.github.j4nh.soundradar.ui.theme.SurfaceHigh
import io.github.j4nh.soundradar.ui.theme.TextMuted
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val START_ANGLE = 150f
private const val SWEEP = 240f

/**
 * Speedometer-style readout: a 240° arc filled up to speed / max expected speed, with the speed
 * in the middle. The arc shows the status color while listening (green = ready).
 */
@Composable
fun SpeedGauge(
    measurement: Measurement?,
    maxSpeedKmh: Float,
    status: Status,
    modifier: Modifier = Modifier,
) {
    val speed by animateFloatAsState(
        targetValue = measurement?.speedKmh?.toFloat() ?: 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "gaugeSpeed",
    )
    val arcColor by animateColorAsState(
        if (status == Status.Idle) Accent else statusColor(status),
        label = "gaugeColor",
    )
    // While listening the empty track takes a faint status tint (green = ready), visible from afar.
    val trackColor by animateColorAsState(
        if (status == Status.Idle) SurfaceHigh else lerp(SurfaceHigh, statusColor(status), 0.35f),
        label = "gaugeTrack",
    )
    val fraction = (speed / maxSpeedKmh).coerceIn(0f, 1f)

    Box(modifier.fillMaxWidth().aspectRatio(1.3f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            // The arc's lowest points are at ±30° below the horizontal: height ≈ 1.5 × radius.
            val radius = min(size.width / 2f, (size.height - stroke * 2) / 1.5f) - stroke
            val center = Offset(size.width / 2f, stroke + radius)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)

            drawArc(trackColor, START_ANGLE, SWEEP, false, topLeft, arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round))
            // Tick marks just inside the arc.
            val ticks = 12
            for (i in 0..ticks) {
                val angle = Math.toRadians((START_ANGLE + SWEEP * i / ticks).toDouble())
                val outer = radius - stroke
                val inner = outer - if (i % 3 == 0) 10.dp.toPx() else 5.dp.toPx()
                drawLine(
                    TextMuted.copy(alpha = 0.5f),
                    Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                    Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            if (fraction > 0f) {
                // Soft glow under the value arc.
                drawArc(arcColor.copy(alpha = 0.18f), START_ANGLE, SWEEP * fraction, false,
                    topLeft, arcSize, style = Stroke(stroke * 2.2f, cap = StrokeCap.Round))
                drawArc(arcColor, START_ANGLE, SWEEP * fraction, false, topLeft, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (measurement == null) "--" else fmt(speed, 1),
                style = SpeedNumberStyle.copy(fontSize = 76.sp, lineHeight = 80.sp),
                color = if (measurement == null) TextMuted else Color.Unspecified,
            )
            Text("KM/H", style = CapsLabelStyle, color = TextMuted)
            Text(
                detailText(measurement),
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text(
            "0",
            style = CapsLabelStyle,
            color = TextMuted,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 36.dp, bottom = 4.dp),
        )
        Text(
            fmt(maxSpeedKmh, 0),
            style = CapsLabelStyle,
            color = TextMuted,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 4.dp),
        )
    }
}
