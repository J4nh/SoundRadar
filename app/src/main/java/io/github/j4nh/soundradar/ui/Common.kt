package io.github.j4nh.soundradar.ui

import androidx.compose.ui.graphics.Color
import io.github.j4nh.soundradar.Status
import io.github.j4nh.soundradar.dsp.Measurement
import io.github.j4nh.soundradar.ui.theme.StatusCooling
import io.github.j4nh.soundradar.ui.theme.StatusIdle
import io.github.j4nh.soundradar.ui.theme.StatusReady
import io.github.j4nh.soundradar.ui.theme.StatusWaiting
import java.util.Locale

internal fun statusColor(status: Status): Color = when (status) {
    Status.Idle -> StatusIdle
    Status.Listening -> StatusReady
    Status.WaitingForWall -> StatusWaiting
    Status.CoolingDown -> StatusCooling
}

internal fun statusText(status: Status) = when (status) {
    Status.Idle -> "Not listening"
    Status.Listening -> "Ready – hit the ball"
    Status.WaitingForWall -> "Hit heard – waiting for wall…"
    Status.CoolingDown -> "Measured – short pause"
}

internal fun detailText(m: Measurement?) =
    m?.let { "${fmt(it.speedMs, 1)} m/s  ·  Δt ${fmt(it.dtSeconds * 1000, 1)} ms" }
        ?: "Waiting for the first hit"

internal fun fmt(value: Double, decimals: Int): String =
    String.format(Locale.getDefault(), "%.${decimals}f", value)

internal fun fmt(value: Float, decimals: Int): String = fmt(value.toDouble(), decimals)
