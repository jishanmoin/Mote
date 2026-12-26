package com.mote.app.features.dashboard

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.R
import com.mote.app.Screen
import com.mote.app.core.design.DotMatrixText
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteIcon
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.features.monitoring.SystemReader
import com.mote.app.features.wallpaper.BitmapLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/** The Mote mark: a bright mote with a halo of dots and one red particle in orbit. */
@Composable
fun MoteLogo(modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val s = LocalMoteStyle.current
    val main = s.onSurface
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val unit = this.size.width / 108f
        drawCircle(main, radius = 11f * unit, center = c)
        for (i in 0 until 8) {
            val a = i * Math.PI / 4.0
            val alpha = when (i % 3) { 0 -> 1f; 1 -> 0.75f; else -> 0.5f }
            drawCircle(
                main.copy(alpha = alpha),
                radius = (2.2f + (i % 3) * 0.6f) * unit,
                center = Offset(c.x + (27f * unit * cos(a)).toFloat(), c.y + (27f * unit * sin(a)).toFloat())
            )
        }
        drawCircle(Color(0xFFFF3B30), radius = 4.2f * unit, center = Offset(77.5f * unit, 36f * unit))
    }
}

private class Tile(val screen: Screen, @DrawableRes val icon: Int, val title: String, val subtitle: String)

private val tiles = listOf(
    Tile(Screen.WALLPAPER, R.drawable.ic_wallpaper, "Wallpaper", "Images, GIF, video"),
    Tile(Screen.LOCKSCREEN, R.drawable.ic_lock, "Lock Screen", "Studio and wallpaper"),
    Tile(Screen.WIDGETS, R.drawable.ic_widgets, "Widget Studio", "10 home widgets"),
    Tile(Screen.FLOATING, R.drawable.ic_float, "Floating", "Overlay widgets"),
    Tile(Screen.MONITOR, R.drawable.ic_monitor, "System Monitor", "Real device stats"),
    Tile(Screen.MUSIC, R.drawable.ic_music, "Music", "Controls and widget"),
    Tile(Screen.WEATHER, R.drawable.ic_weather, "Weather", "Optional, private"),
    Tile(Screen.THEMES, R.drawable.ic_palette, "Theme Manager", "Three looks"),
    Tile(Screen.SETTINGS, R.drawable.ic_settings, "Settings", "Privacy, permissions")
)

@Composable
fun DashboardScreen(onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val style = LocalMoteStyle.current
    val prefs = remember { MotePrefs.get(context) }
    val last by prefs.lastWallpaper.collectAsStateWithLifecycle(initialValue = null)

    val thumb by produceState<ImageBitmap?>(null, last) {
        val item = last
        value = if (item == null) null else withContext(Dispatchers.IO) {
            BitmapLoader.thumbnail(context, item, 640)?.asImageBitmap()
        }
    }
    val battery = remember { SystemReader.battery(context) }

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enter = if (style.reduceMotion) EnterTransition.None
    else fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 10 }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        AnimatedVisibility(visible = shown, enter = enter) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoteLogo(size = 56.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    if (style.dotHeadings) {
                        DotMatrixText("MOTE", dot = 5.dp)
                    } else {
                        Text("Mote", style = MaterialTheme.typography.headlineLarge, color = style.onSurface)
                    }
                    Text("Customize, privately.", style = MaterialTheme.typography.bodyMedium, color = style.subtle)
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        AnimatedVisibility(visible = shown, enter = enter) {
            MoteCard(Modifier.fillMaxWidth(), onClick = { onNavigate(Screen.WALLPAPER) }, padding = 12.dp) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(listOf(style.outline.copy(alpha = 0.35f), style.outline.copy(alpha = 0.12f)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumb
                    if (bmp != null) {
                        Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Text("No wallpaper chosen yet. Tap to pick one.", color = style.subtle, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Wallpaper preview", style = MaterialTheme.typography.titleSmall, color = style.onSurface, modifier = Modifier.weight(1f))
                    MoteBadge("Battery ${battery.percent}%")
                }
            }
        }

        SectionTitle("Explore")
        val rows = tiles.chunked(2)
        rows.forEachIndexed { rowIndex, rowTiles ->
            AnimatedVisibility(visible = shown, enter = enter) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (t in rowTiles) {
                        MoteCard(Modifier.weight(1f), onClick = { onNavigate(t.screen) }) {
                            MoteIcon(t.icon, size = 28.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(t.title, style = MaterialTheme.typography.titleSmall, color = style.onSurface, maxLines = 1)
                            Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = style.subtle, maxLines = 2)
                        }
                    }
                    if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (rowIndex == rows.lastIndex) Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}
