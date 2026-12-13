package io.github.j4nh.soundradar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.j4nh.soundradar.ui.MeasureScreen
import io.github.j4nh.soundradar.ui.theme.SoundRadarTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SoundRadarTheme {
                MeasureScreen()
            }
        }
    }
}
