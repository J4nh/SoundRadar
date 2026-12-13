package io.github.j4nh.soundradar.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.j4nh.soundradar.R
import io.github.j4nh.soundradar.Status
import io.github.j4nh.soundradar.Waveform
import io.github.j4nh.soundradar.dsp.Measurement
import io.github.j4nh.soundradar.ui.theme.Accent
import io.github.j4nh.soundradar.ui.theme.CapsLabelStyle
import io.github.j4nh.soundradar.ui.theme.Danger
import io.github.j4nh.soundradar.ui.theme.OnAccent
import io.github.j4nh.soundradar.ui.theme.Outline
import io.github.j4nh.soundradar.ui.theme.SpeedNumberStyle
import io.github.j4nh.soundradar.ui.theme.StatusCooling
import io.github.j4nh.soundradar.ui.theme.StatusReady
import io.github.j4nh.soundradar.ui.theme.StatusWaiting
import io.github.j4nh.soundradar.ui.theme.Surface as SurfaceColor
import io.github.j4nh.soundradar.ui.theme.TextMuted
import io.github.j4nh.soundradar.ui.theme.TextPrimary

private val CardShape = RoundedCornerShape(20.dp)

@Composable
fun Wordmark() {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = TextPrimary)) { append("SOUND") }
            withStyle(SpanStyle(color = Accent)) { append("RADAR") }
        },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.sp,
    )
}

/** Colored pill with a pulsing dot while the app is waiting for sounds. */
@Composable
fun StatusPill(status: Status, modifier: Modifier = Modifier) {
    val color by animateColorAsState(statusColor(status), label = "pillColor")
    val pulsing = status == Status.Listening || status == Status.WaitingForWall
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    Row(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .graphicsLayer { alpha = if (pulsing) pulse else 1f }
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(statusText(status), color = color, style = MaterialTheme.typography.labelLarge)
    }
}

/** Segmented input level meter (peak dBFS, -60…0). */
@Composable
fun LevelMeter(levelDb: Float, active: Boolean, modifier: Modifier = Modifier) {
    val target = if (active) ((levelDb + 60f) / 60f).coerceIn(0f, 1f) else 0f
    val level by animateFloatAsState(target, tween(80), label = "level")
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("INPUT", style = CapsLabelStyle, color = TextMuted, modifier = Modifier.weight(1f))
            Text(
                if (active) "${fmt(levelDb, 0)} dBFS" else "—",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val segments = 32
            val gap = 3.dp.toPx()
            val w = (size.width - gap * (segments - 1)) / segments
            for (i in 0 until segments) {
                val lit = (i + 0.5f) / segments <= level
                val color = when {
                    !lit -> Outline
                    i < segments * 0.6f -> StatusReady
                    i < segments * 0.85f -> StatusWaiting
                    else -> Danger
                }
                drawRoundRect(
                    color,
                    topLeft = Offset(i * (w + gap), 0f),
                    size = Size(w, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
fun StartStopButton(listening: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    if (listening) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().height(64.dp),
            shape = shape,
            border = BorderStroke(2.dp, Danger),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
        ) { ButtonContent(R.drawable.ic_stop, "STOP") }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth().height(64.dp),
            shape = shape,
        ) { ButtonContent(R.drawable.ic_play, "START") }
    }
}

@Composable
private fun ButtonContent(icon: Int, label: String) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(28.dp))
    Spacer(Modifier.width(10.dp))
    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
}

/** Big round start/stop for the fullscreen view. */
@Composable
fun RoundStartStopButton(listening: Boolean, enabled: Boolean, onClick: () -> Unit, size: Dp = 80.dp) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (listening) Danger else Accent,
            contentColor = if (listening) Color.White else OnAccent,
        ),
    ) {
        Icon(
            painterResource(if (listening) R.drawable.ic_stop else R.drawable.ic_play),
            contentDescription = if (listening) "Stop" else "Start",
            modifier = Modifier.size(size * 0.45f),
        )
    }
}

/** Shows the hitter-to-wall distance; tapping it opens the settings. */
@Composable
fun DistanceChip(text: String, valid: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceColor,
        border = BorderStroke(1.dp, if (valid) Outline else Danger),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("DISTANCE TO WALL", style = CapsLabelStyle, color = TextMuted)
                Text(
                    if (valid) "${text.trim()} m" else "Enter a distance (0.5–100 m)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (valid) TextPrimary else Danger,
                )
            }
            Text("Edit", color = Accent, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Best / average / count over this session's measurements. */
@Composable
fun SessionStats(history: List<Measurement>) {
    val speeds = history.map { it.speedKmh }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("BEST", speeds.maxOrNull()?.let { fmt(it, 1) } ?: "--", "km/h", Modifier.weight(1f))
        StatTile(
            "AVERAGE",
            if (speeds.isEmpty()) "--" else fmt(speeds.average(), 1),
            "km/h",
            Modifier.weight(1f),
        )
        StatTile("HITS", "${speeds.size}", "this session", Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, unit: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceColor)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, style = CapsLabelStyle, color = TextMuted)
        Text(value, style = SpeedNumberStyle.copy(fontSize = 28.sp, letterSpacing = 0.sp))
        Text(unit, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(shape = CardShape, color = SurfaceColor, modifier = modifier.fillMaxWidth()) { content() }
}

/** Sound of the last measurement with the hit and wall impact marked and the flight time shaded. */
@Composable
fun WaveformCard(waveform: Waveform, measurement: Measurement?) {
    val hitColor = Accent
    val wallColor = StatusCooling
    SectionCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("LAST MEASUREMENT", style = CapsLabelStyle, color = TextMuted, modifier = Modifier.weight(1f))
                measurement?.let {
                    Text(
                        "Δt ${fmt(it.dtSeconds * 1000, 1)} ms",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                }
            }
            Canvas(Modifier.fillMaxWidth().height(96.dp).padding(top = 10.dp)) {
                val mid = size.height / 2
                val hitX = waveform.hitFraction * size.width
                val wallX = waveform.wallFraction * size.width
                drawRect(
                    Accent.copy(alpha = 0.08f),
                    topLeft = Offset(hitX, 0f),
                    size = Size(wallX - hitX, size.height),
                )
                val peak = maxOf(waveform.max.maxOrNull() ?: 0f, -(waveform.min.minOrNull() ?: 0f), 1e-6f)
                val columnWidth = size.width / waveform.min.size
                for (i in waveform.min.indices) {
                    val x = i * columnWidth
                    drawLine(
                        TextPrimary.copy(alpha = 0.55f),
                        Offset(x, mid - waveform.max[i] / peak * mid),
                        Offset(x, mid - waveform.min[i] / peak * mid),
                        strokeWidth = maxOf(1f, columnWidth * 0.7f),
                    )
                }
                for ((x, color) in listOf(hitX to hitColor, wallX to wallColor)) {
                    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                }
            }
            Row(Modifier.padding(top = 8.dp)) {
                Text("● HIT", style = CapsLabelStyle, color = hitColor, modifier = Modifier.weight(1f))
                Text("WALL ●", style = CapsLabelStyle, color = wallColor)
            }
        }
    }
}

@Composable
fun HistoryCard(history: List<Measurement>, onClear: () -> Unit) {
    val best = history.maxByOrNull { it.speedKmh }
    SectionCard {
        Column(Modifier.padding(vertical = 4.dp)) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("HISTORY", style = CapsLabelStyle, color = TextMuted, modifier = Modifier.weight(1f))
                TextButton(onClick = onClear) { Text("Clear") }
            }
            history.forEachIndexed { i, m ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Outline)
                HistoryRow(history.size - i, m, isBest = m === best)
            }
        }
    }
}

@Composable
private fun HistoryRow(number: Int, m: Measurement, isBest: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("#$number", color = TextMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(44.dp))
        Text(
            "${fmt(m.speedKmh, 1)} km/h",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (isBest) {
            Text(
                "BEST",
                style = CapsLabelStyle.copy(fontSize = 10.sp),
                color = OnAccent,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            "${fmt(m.dtSeconds * 1000, 0)} ms · ${fmt(m.distanceM, 1)} m",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
    }
}

/** Explains why the microphone is needed after the permission was denied. */
@Composable
fun PermissionCard(permanentlyDenied: Boolean, onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Surface(
        shape = CardShape,
        color = SurfaceColor,
        border = BorderStroke(1.dp, Danger.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = Accent)
                Spacer(Modifier.width(8.dp))
                Text("Microphone access needed", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "SoundRadar times the ball by listening for the hit and the wall impact. " +
                    "Audio is processed live in memory and is never recorded, saved or sent anywhere.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            Button(onClick = if (permanentlyDenied) onOpenSettings else onAllow) {
                Text(if (permanentlyDenied) "Open app settings" else "Allow microphone")
            }
        }
    }
}
