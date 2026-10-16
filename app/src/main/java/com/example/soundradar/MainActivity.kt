package com.example.soundradar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.soundradar.ui.MeasureScreen
import com.example.soundradar.ui.theme.SoundRadarTheme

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
