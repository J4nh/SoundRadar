package io.github.j4nh.soundradar.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.j4nh.soundradar.MainViewModel
import io.github.j4nh.soundradar.R
import io.github.j4nh.soundradar.UiState
import io.github.j4nh.soundradar.ui.theme.Accent
import io.github.j4nh.soundradar.ui.theme.CapsLabelStyle
import io.github.j4nh.soundradar.ui.theme.Outline
import io.github.j4nh.soundradar.ui.theme.StatusReady
import io.github.j4nh.soundradar.ui.theme.Surface
import io.github.j4nh.soundradar.ui.theme.SurfaceHigh
import io.github.j4nh.soundradar.ui.theme.TextMuted
import io.github.j4nh.soundradar.ui.theme.TextPrimary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(state: UiState, vm: MainViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.distanceText,
                    onValueChange = vm::setDistance,
                    label = { Text("Distance hitter → wall") },
                    suffix = { Text("m") },
                    isError = !state.distanceValid,
                    supportingText = if (state.distanceValid) null else {
                        { Text("Enter a distance between 0.5 and 100 m") }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                SetupDiagram()
            }

            SliderSetting(
                title = "Trigger threshold",
                value = "${fmt(state.thresholdDb, 0)} dB",
                help = "How far above background noise a sound must be to count. " +
                    "Lower = more sensitive, higher = fewer false triggers.",
            ) {
                Slider(value = state.thresholdDb, onValueChange = vm::setThreshold, valueRange = 6f..36f)
            }
            SliderSetting(
                title = "Max expected speed",
                value = "${fmt(state.maxSpeedKmh, 0)} km/h",
                help = "Sounds arriving sooner after the hit than this speed allows are ignored " +
                    "(echoes, double contacts). Also the top of the gauge.",
            ) {
                Slider(value = state.maxSpeedKmh, onValueChange = vm::setMaxSpeed, valueRange = 40f..250f)
            }
            SliderSetting(
                title = "Pause after measurement",
                value = if (state.cooldownSeconds < 0.05f) "Off" else "${fmt(state.cooldownSeconds, 1)} s",
                help = "Sounds are ignored for this long after each measurement, e.g. the ball bouncing back.",
            ) {
                Slider(
                    value = state.cooldownSeconds,
                    onValueChange = { vm.setCooldown((it * 2).roundToInt() / 2f) }, // 0.5 s steps
                    valueRange = 0f..10f,
                )
            }

            HorizontalDivider(color = Outline)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_mic),
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Audio stays in memory only – nothing is recorded, saved or sent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                Text(
                    "Audio source: ${state.audioSource}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun SliderSetting(title: String, value: String, help: String, slider: @Composable () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleSmall, color = Accent, fontWeight = FontWeight.Bold)
        }
        Text(help, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        slider()
    }
}

/** Hitter — phone at the midpoint — wall. */
@Composable
private fun SetupDiagram() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceHigh)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val y = size.height / 2
            val left = 7.dp.toPx()
            val right = size.width - 4.dp.toPx()
            drawLine(
                TextMuted,
                Offset(left, y),
                Offset(right, y),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
            drawCircle(Accent, 7.dp.toPx(), Offset(left, y))
            val mid = size.width / 2
            drawRoundRect(
                StatusReady,
                topLeft = Offset(mid - 6.dp.toPx(), y - 11.dp.toPx()),
                size = Size(12.dp.toPx(), 22.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            drawRect(TextPrimary, topLeft = Offset(right - 4.dp.toPx(), 0f), size = Size(4.dp.toPx(), size.height))
        }
        Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("HITTER", style = CapsLabelStyle, color = TextMuted, modifier = Modifier.align(Alignment.CenterStart))
            Text("PHONE", style = CapsLabelStyle, color = StatusReady, modifier = Modifier.align(Alignment.Center))
            Text("WALL", style = CapsLabelStyle, color = TextMuted, modifier = Modifier.align(Alignment.CenterEnd))
        }
        Text(
            "Place the phone halfway between the hitter and the wall.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
