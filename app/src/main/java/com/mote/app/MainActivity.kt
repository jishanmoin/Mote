package com.mote.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.LocalResumeTick
import com.mote.app.core.design.MoteBackground
import com.mote.app.core.design.MoteTheme
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.features.dashboard.DashboardScreen
import com.mote.app.features.floating.FloatingScreen
import com.mote.app.features.lockscreen.LockScreenScreen
import com.mote.app.features.monitoring.MonitorScreen
import com.mote.app.features.music.MusicScreen
import com.mote.app.features.settings.SettingsScreen
import com.mote.app.features.settings.ThemeManagerScreen
import com.mote.app.features.wallpaper.WallpaperScreen
import com.mote.app.features.weather.WeatherScreen
import com.mote.app.features.widgets.WidgetRefresher
import com.mote.app.features.widgets.WidgetStudioScreen
import com.mote.app.services.floating.FloatingController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

enum class Screen {
    DASHBOARD, WALLPAPER, LOCKSCREEN, WIDGETS, FLOATING, MONITOR, MUSIC, WEATHER, THEMES, SETTINGS;

    companion object {
        fun fromName(name: String?): Screen? = values().firstOrNull { it.name == name }
    }
}

class MainActivity : ComponentActivity() {

    private val resumeTick = mutableIntStateOf(0)
    private val requestedScreen = mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = MotePrefs.get(this)
        // One quick read so the first frame already uses the saved theme (no flash of the wrong theme).
        val initialUi = runBlocking { prefs.ui.first() }
        requestedScreen.value = Screen.fromName(intent?.getStringExtra(EXTRA_SCREEN))

        setContent {
            val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = initialUi)
            CompositionLocalProvider(LocalResumeTick provides resumeTick.intValue) {
                MoteTheme(ui) {
                    MoteRoot(
                        requested = requestedScreen.value,
                        onRequestConsumed = { requestedScreen.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Screen.fromName(intent.getStringExtra(EXTRA_SCREEN))?.let { requestedScreen.value = it }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue = resumeTick.intValue + 1
        lifecycleScope.launch {
            // App is in the foreground here, which is when Android allows starting the foreground service.
            FloatingController.sync(applicationContext)
            WidgetRefresher.refreshAll(applicationContext)
        }
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
    }
}

@Composable
fun MoteRoot(requested: Screen?, onRequestConsumed: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.DASHBOARD) }
    val reduce = LocalMoteStyle.current.reduceMotion

    LaunchedEffect(requested) {
        if (requested != null) {
            screen = requested
            onRequestConsumed()
        }
    }
    BackHandler(enabled = screen != Screen.DASHBOARD) { screen = Screen.DASHBOARD }

    val back: () -> Unit = { screen = Screen.DASHBOARD }

    MoteBackground {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                if (reduce) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 14 }) togetherWith fadeOut(tween(120))
                }
            },
            label = "navigation"
        ) { target ->
            when (target) {
                Screen.DASHBOARD -> DashboardScreen(onNavigate = { screen = it })
                Screen.WALLPAPER -> WallpaperScreen(back)
                Screen.LOCKSCREEN -> LockScreenScreen(back)
                Screen.WIDGETS -> WidgetStudioScreen(back)
                Screen.FLOATING -> FloatingScreen(back)
                Screen.MONITOR -> MonitorScreen(back)
                Screen.MUSIC -> MusicScreen(back)
                Screen.WEATHER -> WeatherScreen(back)
                Screen.THEMES -> ThemeManagerScreen(back)
                Screen.SETTINGS -> SettingsScreen(back)
            }
        }
    }
}
