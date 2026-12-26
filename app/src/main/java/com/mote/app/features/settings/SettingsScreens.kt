package com.mote.app.features.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.BuildConfig
import com.mote.app.core.common.toast
import com.mote.app.core.design.BadgeTone
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.ChipRow
import com.mote.app.core.design.DotMatrixText
import com.mote.app.core.design.KeyValueRow
import com.mote.app.core.design.LocalMoteStyle
import com.mote.app.core.design.LocalResumeTick
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteChip
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.SwitchRow
import com.mote.app.core.design.TitleText
import com.mote.app.core.preferences.AppearanceMode
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.ThemeStyle
import com.mote.app.core.preferences.UiSettings
import com.mote.app.features.music.MusicAccess
import com.mote.app.features.wallpaper.RotationScheduler
import com.mote.app.features.weather.WeatherRepository
import com.mote.app.services.floating.FloatingController
import kotlinx.coroutines.launch

@Composable
fun ThemeManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val scope = rememberCoroutineScope()
    val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = UiSettings())
    val current = LocalMoteStyle.current

    MoteScreen(title = "Theme Manager", onBack = onBack) {
        BodyText("Tap a theme to switch instantly. No restart needed.", subtle = true)
        for (style in ThemeStyle.values()) {
            val selected = ui.style == style
            MoteCard(Modifier.fillMaxWidth(), onClick = { scope.launch { prefs.setStyle(style) } }) {
                ThemeSwatch(style, current.dark)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TitleText(style.label)
                        BodyText(style.blurb, subtle = true)
                    }
                    if (selected) MoteBadge("Active", BadgeTone.OK)
                }
            }
        }

        SectionTitle("Appearance")
        MoteCard(Modifier.fillMaxWidth()) {
            ChipRow {
                for (mode in AppearanceMode.values()) {
                    MoteChip(mode.label, ui.appearance == mode, { scope.launch { prefs.setAppearance(mode) } })
                }
            }
            Spacer(Modifier.height(8.dp))
            BodyText(
                "Material You uses your wallpaper colors on Android 12 and newer; older versions use a standard Material palette.",
                subtle = true
            )
        }
    }
}

@Composable
private fun ThemeSwatch(style: ThemeStyle, dark: Boolean) {
    val shape = RoundedCornerShape(16.dp)
    val bg: Brush
    val fg: Color
    when (style) {
        ThemeStyle.NOTHING -> {
            bg = Brush.verticalGradient(if (dark) listOf(Color.Black, Color.Black) else listOf(Color(0xFFF4F4F4), Color(0xFFF4F4F4)))
            fg = if (dark) Color.White else Color.Black
        }
        ThemeStyle.GLASS -> {
            bg = if (dark) Brush.linearGradient(listOf(Color(0xFF1A1240), Color(0xFF0B3A5B)))
            else Brush.linearGradient(listOf(Color(0xFFD6E4FF), Color(0xFFF1DFFF)))
            fg = if (dark) Color.White else Color(0xFF0D1330)
        }
        ThemeStyle.MATERIAL_YOU -> {
            val p = MaterialTheme.colorScheme.primaryContainer
            bg = Brush.linearGradient(listOf(p, MaterialTheme.colorScheme.tertiaryContainer))
            fg = MaterialTheme.colorScheme.onPrimaryContainer
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.2f), shape)
            .padding(14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        when (style) {
            ThemeStyle.NOTHING -> DotMatrixText("12:30", color = fg, dot = 4.dp)
            ThemeStyle.GLASS -> Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(fg.copy(alpha = 0.14f))
                    .border(1.dp, fg.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).padding(horizontal = 18.dp, vertical = 10.dp)
            ) { Text("12:30", color = fg, style = MaterialTheme.typography.headlineSmall) }
            ThemeStyle.MATERIAL_YOU -> Box(
                Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) { Text("12:30", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.headlineSmall) }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val scope = rememberCoroutineScope()
    val tick = LocalResumeTick.current
    val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = UiSettings())
    var confirmReset by remember { mutableStateOf(false) }

    val overlay = remember(tick) { FloatingController.canDrawOverlays(context) }
    val listener = remember(tick) { MusicAccess.isGranted(context) }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all Mote data?") },
            text = {
                Text(
                    "This clears every setting Mote stores (theme, lock studio design, widget styles, playlist, weather, floating " +
                        "positions) and stops background jobs. Your photos and videos are not touched."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        FloatingController.stop(context)
                        RotationScheduler.cancel(context)
                        WeatherRepository.cancel(context)
                        prefs.clearAll()
                        context.toast("Mote data cleared")
                    }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }

    MoteScreen(title = "Settings", onBack = onBack) {
        SectionTitle("Interface")
        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("Theme: ${ui.style.label}. Change it in Theme Manager.", subtle = true)
            Spacer(Modifier.height(8.dp))
            ChipRow {
                for (mode in AppearanceMode.values()) {
                    MoteChip(mode.label, ui.appearance == mode, { scope.launch { prefs.setAppearance(mode) } })
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow(
                title = "Reduce motion",
                subtitle = "Turns off press and screen transition animations",
                checked = ui.reduceMotion,
                onCheckedChange = { scope.launch { prefs.setReduceMotion(it) } }
            )
        }

        SectionTitle("Permissions")
        MoteCard(Modifier.fillMaxWidth()) {
            PermissionRow("Set wallpaper", "Granted at install. Used only when you press Apply.", true)
            PermissionRow("Display over other apps", "Floating widgets only. Never requested automatically.", overlay)
            PermissionRow("Notification access", "Music widget and controls only. Never reads notifications.", listener)
            PermissionRow("Internet", "Used only if you enable Weather (open-meteo.com).", true)
            Spacer(Modifier.height(8.dp))
            MoteButton(
                text = "Open Android app settings",
                outlined = true,
                onClick = {
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        )
                    } catch (e: ActivityNotFoundException) {
                        context.toast("Could not open app settings")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionTitle("Privacy")
        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("No account. No analytics. No telemetry. No ads. Settings are stored only on this phone. " +
                "The only network request Mote can make is the optional weather lookup, and only after you turn it on.")
        }

        SectionTitle("Data")
        MoteCard(Modifier.fillMaxWidth()) {
            MoteButton("Reset all Mote data", { confirmReset = true }, Modifier.fillMaxWidth(), outlined = true)
        }

        SectionTitle("About")
        MoteCard(Modifier.fillMaxWidth()) {
            KeyValueRow("Version", BuildConfig.VERSION_NAME)
            KeyValueRow("Package", "com.mote.app")
            KeyValueRow("License", "MIT")
            Spacer(Modifier.padding(bottom = 2.dp))
        }
    }
}

@Composable
private fun PermissionRow(title: String, detail: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            TitleText(title)
            BodyText(detail, subtle = true)
        }
        MoteBadge(if (ok) "OK" else "Off", if (ok) BadgeTone.OK else BadgeTone.INFO)
    }
}
