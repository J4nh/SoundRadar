package io.github.j4nh.soundradar.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.j4nh.soundradar.MainViewModel
import io.github.j4nh.soundradar.R
import io.github.j4nh.soundradar.Status
import io.github.j4nh.soundradar.ui.theme.TextMuted

@Composable
fun MeasureScreen(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val activity = view.context as? Activity
    val snackbar = remember { SnackbarHostState() }

    // --- Microphone permission -------------------------------------------------------------
    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    var micGranted by remember { mutableStateOf(hasMic()) }
    var micDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
        micDenied = !granted
        if (granted) vm.toggleListening()
    }
    // Pick up a permission granted from the system settings screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        micGranted = hasMic()
        if (micGranted) micDenied = false
    }
    // Once the system stops showing the dialog, the user can only grant it in app settings.
    val permanentlyDenied = micDenied && activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
    val requestMic = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }

    // --- Lifecycle ---------------------------------------------------------------------------
    // The microphone only works in the foreground; stop cleanly when the app is left.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) vm.stop()
    }

    val listening = state.status != Status.Idle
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
        if (micGranted || listening) vm.toggleListening() else requestMic()
    }
    val startEnabled = listening || state.distanceValid

    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // The main screen stays portrait; fullscreen follows the phone's orientation (ignoring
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
            startEnabled = startEnabled,
            onExit = { fullscreen = false },
        )
        return
    }

    if (showSettings) {
        SettingsSheet(state, vm, onDismiss = { showSettings = false })
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TopBar(onFullscreen = { fullscreen = true }, onSettings = { showSettings = true })
            SpeedGauge(
                measurement = state.last,
                maxSpeedKmh = state.maxSpeedKmh,
                status = state.status,
                modifier = Modifier.widthIn(max = 380.dp),
            )
            StatusPill(state.status)
            LevelMeter(state.levelDb, listening, Modifier.fillMaxWidth())
            StartStopButton(listening = listening, enabled = startEnabled, onClick = toggleListening)
            DistanceChip(state.distanceText, state.distanceValid, onClick = { showSettings = true })
            if (micDenied && !micGranted) {
                PermissionCard(permanentlyDenied, onAllow = requestMic, onOpenSettings = openAppSettings)
            }
            SessionStats(state.history)
            state.waveform?.let { WaveformCard(it, state.last) }
            if (state.history.isNotEmpty()) HistoryCard(state.history, onClear = vm::clearHistory)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TopBar(onFullscreen: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Wordmark()
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onFullscreen) {
            Icon(painterResource(R.drawable.ic_fullscreen), contentDescription = "Fullscreen", tint = TextMuted)
        }
        IconButton(onClick = onSettings) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings", tint = TextMuted)
        }
    }
}
