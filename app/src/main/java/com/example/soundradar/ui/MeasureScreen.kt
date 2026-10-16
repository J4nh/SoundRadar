package com.example.soundradar.ui

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.layout.Box
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.soundradar.MainViewModel
import com.example.soundradar.Status
import com.example.soundradar.UiState
import com.example.soundradar.Waveform
import com.example.soundradar.dsp.Measurement
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MeasureScreen(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) vm.toggleListening() }

    // The microphone only works in the foreground; stop cleanly when the app is left.
    val activity = LocalView.current.context as? Activity
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) vm.stop()
    }

    val listening = state.status != Status.Idle
    val view = LocalView.current
    DisposableEffect(listening) {
        view.keepScreenOn = listening
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.dismissMessage()
        }
    }

    val toggleListening = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted || listening) {
            vm.toggleListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var fullscreen by rememberSaveable { mutableStateOf(false) }
    // The settings screen stays portrait; fullscreen follows the phone's orientation (ignoring
    // the rotation lock, so the speed can be shown in landscape on a court).
    DisposableEffect(fullscreen) {
        activity?.requestedOrientation = if (fullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDispose { }
    }
    if (fullscreen) {
        FullscreenSpeed(
            state = state,
            onToggleListening = toggleListening,
            startEnabled = listening || state.distanceValid,
            onExit = { fullscreen = false },
        )
        return
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item { SpeedCard(state) }
            item { LevelBar(state.levelDb, listening) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = toggleListening,
                        enabled = listening || state.distanceValid,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (listening) "Stop" else "Start") }
                    OutlinedButton(onClick = { fullscreen = true }) { Text("Fullscreen") }
                    OutlinedButton(onClick = vm::saveClip) { Text("Save clip") }
                }
            }
            state.waveform?.let { item { WaveformView(it) } }
            item { Settings(state, vm) }
            if (state.history.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("History", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::clearHistory) { Text("Clear") }
                    }
                }
                itemsIndexed(state.history) { i, m -> HistoryRow(state.history.size - i, m) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** Container and content colors of the speed display: green while ready to measure. */
@Composable
private fun speedColors(status: Status): Pair<Color, Color> {
    val ready = status == Status.Listening || status == Status.WaitingForWall
    val container by animateColorAsState(
        if (ready) ReadyGreen else MaterialTheme.colorScheme.primaryContainer,
        label = "speedContainer",
    )
    val content by animateColorAsState(
        if (ready) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
        label = "speedContent",
    )
    return container to content
}

private fun statusText(status: Status) = when (status) {
    Status.Idle -> "Not listening"
    Status.Listening -> "Listening – hit the ball"
    Status.WaitingForWall -> "Hit heard – waiting for wall…"
    Status.CoolingDown -> "Measured – pausing before next hit"
}

private fun detailText(m: Measurement?) =
    m?.let { "${fmt(it.speedMs, 1)} m/s  ·  Δt ${fmt(it.dtSeconds * 1000, 1)} ms" } ?: " "

@Composable
private fun SpeedCard(state: UiState) {
    val (container, content) = speedColors(state.status)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val m = state.last
            Text(
                text = m?.let { fmt(it.speedKmh, 1) } ?: "--",
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("km/h", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(text = detailText(m), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Text(text = statusText(state.status), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Only the speed, as large as the screen allows, for reading from a distance. */
@Composable
private fun FullscreenSpeed(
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

    val (container, content) = speedColors(state.status)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(container)
            .safeDrawingPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(statusText(state.status), color = content, style = MaterialTheme.typography.titleLarge)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                BasicText(
                    text = state.last?.let { fmt(it.speedKmh, 1) } ?: "--",
                    style = TextStyle(color = content, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 400.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("km/h", color = content, fontSize = 32.sp)
            Spacer(Modifier.height(12.dp))
            Text(detailText(state.last), color = content, style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onToggleListening, enabled = startEnabled, modifier = Modifier.weight(1f)) {
                Text(if (state.status == Status.Idle) "Start" else "Stop")
            }
            OutlinedButton(
                onClick = onExit,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
            ) { Text("Exit fullscreen") }
        }
    }
}

@Composable
private fun LevelBar(levelDb: Float, listening: Boolean) {
    Column {
        Text(
            text = if (listening) "Input level ${fmt(levelDb.toDouble(), 0)} dBFS" else "Input level",
            style = MaterialTheme.typography.labelMedium,
        )
        LinearProgressIndicator(
            progress = { ((levelDb + 60f) / 60f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
private fun WaveformView(waveform: Waveform) {
    val wave = MaterialTheme.colorScheme.onSurfaceVariant
    val hit = MaterialTheme.colorScheme.primary
    val wall = MaterialTheme.colorScheme.tertiary
    Column {
        Text("Last measurement (sound)", style = MaterialTheme.typography.labelMedium)
        Canvas(Modifier.fillMaxWidth().height(100.dp).padding(top = 4.dp)) {
            val mid = size.height / 2
            val peak = maxOf(waveform.max.maxOrNull() ?: 0f, -(waveform.min.minOrNull() ?: 0f), 1e-6f)
            val columnWidth = size.width / waveform.min.size
            for (i in waveform.min.indices) {
                val x = i * columnWidth
                drawLine(
                    wave,
                    Offset(x, mid - waveform.max[i] / peak * mid),
                    Offset(x, mid - waveform.min[i] / peak * mid),
                    strokeWidth = maxOf(1f, columnWidth),
                )
            }
            for ((fraction, color) in listOf(waveform.hitFraction to hit, waveform.wallFraction to wall)) {
                val x = fraction * size.width
                drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4f)
            }
        }
        Row {
            Text("■ hit  ", color = hit, style = MaterialTheme.typography.labelSmall)
            Text("■ wall", color = wall, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Settings(state: UiState, vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        OutlinedTextField(
            value = state.distanceText,
            onValueChange = vm::setDistance,
            label = { Text("Distance hitter → wall (m)") },
            isError = !state.distanceValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            supportingText = {
                Text("Place the phone halfway between the hitter and the wall.")
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Trigger threshold: ${fmt(state.thresholdDb.toDouble(), 0)} dB above background",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Lower = more sensitive, higher = fewer false triggers",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(value = state.thresholdDb, onValueChange = vm::setThreshold, valueRange = 6f..36f)
        Text("Max expected speed: ${fmt(state.maxSpeedKmh.toDouble(), 0)} km/h", style = MaterialTheme.typography.bodyMedium)
        Slider(value = state.maxSpeedKmh, onValueChange = vm::setMaxSpeed, valueRange = 40f..250f)
        Text(
            "Pause after measurement: " +
                if (state.cooldownSeconds < 0.05f) "off" else "${fmt(state.cooldownSeconds.toDouble(), 1)} s",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Sounds are ignored for this long after each measurement",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = state.cooldownSeconds,
            onValueChange = { vm.setCooldown((it * 2).roundToInt() / 2f) }, // 0.5 s steps
            valueRange = 0f..10f,
        )
        Text(
            "Audio source: ${state.audioSource}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HistoryRow(number: Int, m: Measurement) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("#$number", modifier = Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium)
        Text("${fmt(m.speedKmh, 1)} km/h", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(
            "${fmt(m.dtSeconds * 1000, 0)} ms · ${fmt(m.distanceM, 1)} m",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val ReadyGreen = Color(0xFF2E7D32)

private fun fmt(value: Double, decimals: Int) = String.format(Locale.getDefault(), "%.${decimals}f", value)
