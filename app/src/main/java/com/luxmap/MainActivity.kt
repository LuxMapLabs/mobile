package com.luxmap

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.luxmap.core.network.ConnectivityObserver
import com.luxmap.core.sync.SyncQueueManager
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.ThemePreferences
import com.luxmap.core.ui.clearFocusOnTapOutside
import com.luxmap.core.ui.components.reapplyLightStatusBarIcons
import com.luxmap.feature.auth.data.AuthRepository
import com.luxmap.navigation.NavGraph
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

// No safeDrawing inset padding here on purpose — each screen decides for itself which parts
// bleed under the status/navigation bars (e.g. a full-bleed map or hero background) and which
// parts need statusBarsPadding()/navigationBarsPadding()/windowInsetsPadding(safeDrawing). A
// blanket padding here would force every screen's background into the same inset-safe box,
// leaving the background color visible in a gap at the screen edges on screens that want to
// bleed to the edge.
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var connectivityObserver: ConnectivityObserver

    @Inject
    lateinit var syncQueueManager: SyncQueueManager

    @Inject
    lateinit var themePreferences: ThemePreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // savedInstanceState is null only on a fresh launch. When Android restores the app after
        // killing its process it is not null, so a user in the middle of work is not logged out.
        // This must finish before LoginViewModel reads the login state, so it blocks briefly
        // (one local DataStore read).
        if (savedInstanceState == null) {
            runBlocking { authRepository.endSessionIfNotRemembered() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                syncQueueManager.syncWhenOnline(connectivityObserver.isOnline, authRepository.observeIsLoggedIn())
            }
        }
        enableEdgeToEdge()
        val initialThemeMode = runBlocking { themePreferences.themeMode.first() }
        setContent {
            val themeMode by themePreferences.themeMode.collectAsState(initial = initialThemeMode)
            val darkTheme = themeMode.useDark(isSystemInDarkTheme())
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                )
                reapplyLightStatusBarIcons()
                onDispose {}
            }
            LuxMapTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize().clearFocusOnTapOutside(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    NavGraph()
                }
            }
        }
    }
}

private val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
