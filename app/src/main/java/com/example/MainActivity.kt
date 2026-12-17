package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.navigation.AdaptiveDuaNavGraph
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AdaptiveDuaApplication
        setContent {
            val themeMode by app.prefsRepository.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.SYSTEM,
            )
            AdaptiveDuaTheme(themeMode = themeMode) {
                AdaptiveDuaNavGraph()
            }
        }
    }
}
