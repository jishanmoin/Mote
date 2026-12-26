package com.mote.app.features.floating

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mote.app.core.common.toast
import com.mote.app.core.design.BadgeTone
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.ColorSwatches
import com.mote.app.core.design.LocalResumeTick
import com.mote.app.core.design.MoteBadge
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.NoteBox
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.design.SliderRow
import com.mote.app.core.design.SwitchRow
import com.mote.app.core.design.TitleText
import com.mote.app.core.preferences.FloatingConfig
import com.mote.app.core.preferences.FloatingType
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.services.floating.FloatingController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FloatingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { MotePrefs.get(context) }
    val scope = rememberCoroutineScope()
    val tick = LocalResumeTick.current

    val configs by prefs.floatingConfigs.collectAsStateWithLifecycle(
        initialValue = FloatingType.values().associateWith { FloatingConfig.defaultFor(it) }
    )
    val hidden by prefs.floatingHidden.collectAsStateWithLifecycle(initialValue = false)
    val canDraw = remember(tick) { FloatingController.canDrawOverlays(context) }
    var showExplain by remember { mutableStateOf(false) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val notifGranted = remember(tick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    if (showExplain) {
        AlertDialog(
            onDismissRequest = { showExplain = false },
            title = { Text("Display over other apps") },
            text = {
                Text(
                    "Floating widgets are small windows that stay on top of other apps. Android calls this " +
                        "\"Display over other apps\" and requires you to allow it in Settings. Mote only uses it to " +
                        "draw the widgets you switch on. It does not read what is on your screen. " +
                        "You can turn it off at any time, and the rest of Mote keeps working without it."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showExplain = false
                    try {
                        context.startActivity(FloatingController.overlaySettingsIntent(context))
                    } catch (e: ActivityNotFoundException) {
                        context.toast("Could not open the overlay settings on this device")
                    }
                }) { Text("Continue to Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showExplain = false }) { Text("Not now") }
            }
        )
    }

    MoteScreen(title = "Floating Widgets", onBack = onBack) {
        MoteCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TitleText("Overlay permission")
                Spacer(Modifier.width(10.dp))
                MoteBadge(if (canDraw) "Granted" else "Off", if (canDraw) BadgeTone.OK else BadgeTone.WARN)
            }
            Spacer(Modifier.height(8.dp))
            BodyText(
                if (canDraw) {
                    "Mote can draw floating widgets. Switch them on below."
                } else {
                    "Floating widgets need Android's \"Display over other apps\" permission. " +
                        "Mote never asks for it automatically. Tap the button to read what it is used for first."
                },
                subtle = true
            )
            if (!canDraw) {
                Spacer(Modifier.height(10.dp))
                MoteButton("Learn more and allow", { showExplain = true }, Modifier.fillMaxWidth())
            }
            if (canDraw && !notifGranted) {
                Spacer(Modifier.height(10.dp))
                BodyText(
                    "Android shows a small notification while floating widgets run. Allow notifications so you can see it and use its Hide / Turn off buttons.",
                    subtle = true
                )
                Spacer(Modifier.height(8.dp))
                MoteButton(
                    "Allow notifications",
                    {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    Modifier.fillMaxWidth(),
                    outlined = true
                )
            }
        }

        MoteCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                title = "Hide all floating widgets",
                subtitle = "Temporarily removes them from the screen without changing their settings",
                checked = hidden,
                enabled = canDraw,
                onCheckedChange = { scope.launch { prefs.setFloatingHidden(it) } }
            )
        }

        SectionTitle("Widgets")
        for (type in FloatingType.values()) {
            val saved = configs[type] ?: FloatingConfig.defaultFor(type)
            FloatingTypeCard(
                type = type,
                saved = saved,
                canDraw = canDraw,
                onSave = { cfg ->
                    scope.launch {
                        prefs.setFloating(type, cfg)
                        if (cfg.enabled) FloatingController.sync(context)
                    }
                }
            )
        }

        NoteBox(
            "Drag a floating widget to move it; the position is remembered. The service runs only while at least one " +
                "widget is on, and stops itself when you turn them all off. Floating music controls also need notification access (see Music).",
        )
    }
}

@Composable
private fun FloatingTypeCard(
    type: FloatingType,
    saved: FloatingConfig,
    canDraw: Boolean,
    onSave: (FloatingConfig) -> Unit
) {
    val latestSaved by rememberUpdatedState(saved)
    var local by remember(type) { mutableStateOf(saved) }

    // Debounced persistence for the sliders and colours. Position (x, y) always comes from the stored
    // value because the overlay itself updates it while being dragged.
    LaunchedEffect(local) {
        if (local.copy(x = latestSaved.x, y = latestSaved.y, enabled = latestSaved.enabled) != latestSaved) {
            delay(350)
            onSave(local.copy(x = latestSaved.x, y = latestSaved.y, enabled = latestSaved.enabled))
        }
    }

    MoteCard(Modifier.fillMaxWidth()) {
        SwitchRow(
            title = type.label,
            subtitle = if (canDraw) type.description else "Needs overlay permission",
            checked = saved.enabled,
            enabled = canDraw,
            onCheckedChange = { on -> onSave(local.copy(x = latestSaved.x, y = latestSaved.y, enabled = on)) }
        )
        if (saved.enabled) {
            Spacer(Modifier.height(10.dp))
            SliderRow(
                label = "Transparency (background opacity)",
                value = local.alphaPct.toFloat(),
                onValueChange = { local = local.copy(alphaPct = it.toInt()) },
                valueRange = 10f..100f,
                valueText = "${local.alphaPct}%"
            )
            SliderRow(
                label = "Size",
                value = local.textSizeSp,
                onValueChange = { local = local.copy(textSizeSp = it) },
                valueRange = 12f..40f,
                valueText = "${local.textSizeSp.toInt()} sp"
            )
            Spacer(Modifier.height(4.dp))
            BodyText("Text color", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = local.colorArgb, onPick = { local = local.copy(colorArgb = it) })
            Spacer(Modifier.height(10.dp))
            MoteButton(
                text = "Reset position",
                outlined = true,
                onClick = {
                    val d = FloatingConfig.defaultFor(type)
                    onSave(local.copy(x = d.x, y = d.y, enabled = true))
                }
            )
        }
    }
}
