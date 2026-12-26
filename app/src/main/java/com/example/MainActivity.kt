package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.navigation.AdaptiveDuaNavGraph
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppAccentColor
import com.example.ui.theme.AppThemeMode
import com.example.widget.WidgetActionParams

class MainActivity : ComponentActivity() {

    private var openDuaIdRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openDuaIdRequest = extractOpenDuaId(intent)
        val app = application as AdaptiveDuaApplication
        setContent {
            val themeMode by app.prefsRepository.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.SYSTEM,
            )
            val accentColor by app.prefsRepository.accentColor.collectAsStateWithLifecycle(
                initialValue = AppAccentColor.GREEN,
            )
            val appFontScale by app.prefsRepository.appFontScale.collectAsStateWithLifecycle(
                initialValue = 1.0f,
            )
            AdaptiveDuaTheme(
                themeMode = themeMode,
                accentColor = accentColor,
                appFontScale = appFontScale,
            ) {
                AdaptiveDuaNavGraph(
                    openDuaIdRequest = openDuaIdRequest,
                    onOpenDuaRequestHandled = { openDuaIdRequest = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val duaId = extractOpenDuaId(intent)
        if (!duaId.isNullOrBlank()) {
            openDuaIdRequest = duaId
        }
    }

    private fun extractOpenDuaId(intent: Intent?): String? {
        val fromExtra = intent?.getStringExtra(WidgetActionParams.KEY_OPEN_DUA_ID.name)
            ?.takeIf { it.isNotBlank() }
        if (fromExtra != null) return fromExtra
        val uri = intent?.data ?: return null
        if (uri.scheme == "adaptivedua" && uri.host == "dua") {
            return uri.lastPathSegment?.takeIf { it.isNotBlank() }
        }
        return null
    }
}
