package com.example.stickyar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.example.stickyar.ui.StickyNotesApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFB7C4FF),
                    secondary = Color(0xFFB7D9D0),
                    background = Color(0xFF10151D),
                    surface = Color(0xFF1A222D)
                )
            ) {
                StickyNotesApp()
            }
        }
    }
}
