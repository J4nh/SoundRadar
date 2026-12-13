package io.github.j4nh.soundradar.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.j4nh.soundradar.R
import io.github.j4nh.soundradar.Status
import io.github.j4nh.soundradar.UiState
import io.github.j4nh.soundradar.ui.theme.Background
import io.github.j4nh.soundradar.ui.theme.CapsLabelStyle
import io.github.j4nh.soundradar.ui.theme.SpeedNumberStyle
import io.github.j4nh.soundradar.ui.theme.TextMuted
import io.github.j4nh.soundradar.ui.theme.TextPrimary

/** Only the speed, as large as the screen allows, for reading from a distance. */
@Composable
fun FullscreenSpeed(
    state: UiState,
    onToggleListening: () -> Unit,
    startEnabled: Boolean,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onExit)
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // The whole screen takes a dark tint of the status color, readable from across a court.
    val tint by animateColorAsState(statusColor(state.status), label = "fullscreenTint")
    val listening = state.status != Status.Idle

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(lerp(Background, tint, 0.22f))
            .safeDrawingPadding()
            .padding(16.dp),
    ) {
        val controls = @Composable {
            OutlinedIconButton(
                onClick = onExit,
                modifier = Modifier.size(56.dp),
                border = BorderStroke(1.dp, TextMuted),
            ) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "Exit fullscreen", tint = TextPrimary)
            }
            RoundStartStopButton(listening = listening, enabled = startEnabled, onClick = onToggleListening)
            Spacer(Modifier.size(56.dp)) // balances the exit button so start/stop stays centered
        }
        if (maxWidth > maxHeight) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeedReadout(state, Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier.padding(start = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { controls() }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SpeedReadout(state, Modifier.weight(1f).fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) { controls() }
            }
        }
    }
}

@Composable
private fun SpeedReadout(state: UiState, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        StatusPill(state.status)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BasicText(
                text = state.last?.let { fmt(it.speedKmh, 1) } ?: "--",
                style = SpeedNumberStyle.copy(color = TextPrimary, textAlign = TextAlign.Center),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 400.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text("KM/H", style = CapsLabelStyle.copy(fontSize = 22.sp, letterSpacing = 4.sp), color = TextMuted)
        Spacer(Modifier.height(10.dp))
        Text(detailText(state.last), style = MaterialTheme.typography.titleMedium, color = TextMuted)
    }
}
