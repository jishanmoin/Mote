package com.mote.app.features.glass

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.mote.app.core.common.MoteLog
import com.mote.app.core.design.BodyText
import com.mote.app.core.design.ChipRow
import com.mote.app.core.design.ColorSwatches
import com.mote.app.core.design.MoteBackground
import com.mote.app.core.design.MoteButton
import com.mote.app.core.design.MoteCard
import com.mote.app.core.design.MoteChip
import com.mote.app.core.design.MoteScreen
import com.mote.app.core.design.MoteTheme
import com.mote.app.core.design.SectionTitle
import com.mote.app.core.preferences.MotePrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Editor for the Quick Settings widgets (Phase 2E-2). Opens when one is added and from the
 * launcher's "Reconfigure". Shows what each control really does on this phone and lets the person
 * open the two special-permission pages (Modify system settings, Do Not Disturb access).
 */
class QsConfigActivity : ComponentActivity() {

    private val resumeTick = androidx.compose.runtime.mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++   // permissions may have been granted on a settings page: re-read them
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val kind = GlassKind.fromAppWidgetId(this, appWidgetId)
        if (kind == null || !kind.isQuickSettings) { finish(); return }

        val prefs = MotePrefs.get(this)
        val initialUi = runBlocking { prefs.ui.first() }
        val initialCfg = runBlocking { GlassStore.get(this@QsConfigActivity).config(appWidgetId) }
        val design = kind.designs.firstOrNull { it.id == initialCfg.design } ?: kind.designs.first()
        val start = initialCfg.copy(design = design.id)

        setContent {
            val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = initialUi)
            MoteTheme(ui) {
                MoteBackground {
                    QsEditor(kind, start, resumeTick, onCancel = { finish() }, onSave = { c -> save(kind, appWidgetId, c) })
                }
            }
        }
    }

    private fun save(kind: GlassKind, appWidgetId: Int, cfg: GlassConfig) {
        lifecycleScope.launch {
            try {
                GlassStore.get(this@QsConfigActivity).save(appWidgetId, cfg)
                GlassMidnight.schedule(this@QsConfigActivity)
                val glanceId = GlanceAppWidgetManager(this@QsConfigActivity).getGlanceIdBy(appWidgetId)
                kind.widget().update(this@QsConfigActivity, glanceId)
            } catch (e: Exception) {
                MoteLog.w("Quick Settings configuration save failed", e)
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

private fun describe(tap: QsTap): String = when {
    tap.isNone -> "Nothing (not available on this phone)."
    tap.op != null -> when (tap.op) {
        QsOp.TORCH -> "Switches the torch on or off."
        QsOp.ROTATE -> "Switches auto-rotate on or off."
        QsOp.DND -> "Switches Do Not Disturb on or off."
        QsOp.RINGER -> "Sets the ringer to " + tap.arg.lowercase() + "."
        QsOp.VOLUME -> "Changes the media volume by one step."
        QsOp.BRIGHTNESS -> "Changes the brightness by ${QsMath.BRIGHTNESS_STEP_PCT} points."
    }
    else -> when (tap.panel) {
        QsPanel.INTERNET -> "Opens the internet panel (Wi-Fi and mobile data)."
        QsPanel.WIFI -> "Opens Wi-Fi settings."
        QsPanel.BLUETOOTH -> "Opens Bluetooth settings."
        QsPanel.AIRPLANE -> "Opens airplane-mode settings."
        QsPanel.LOCATION -> "Opens location settings."
        QsPanel.DISPLAY -> "Opens display settings."
        QsPanel.ALARMS -> "Opens your alarms."
        QsPanel.WIRELESS -> "Opens network settings."
        QsPanel.WRITE_SETTINGS -> "Opens the \"Modify system settings\" page for Mote. Allow it once and the control works."
        QsPanel.POLICY_ACCESS -> "Opens the \"Do Not Disturb access\" page for Mote. Allow it once and the control works."
        null -> ""
    }
}

@Composable
private fun QsEditor(kind: GlassKind, initial: GlassConfig, resumeTick: androidx.compose.runtime.MutableIntState, onCancel: () -> Unit, onSave: (GlassConfig) -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(initial) }
    var qv by remember { mutableStateOf<QsView?>(null) }
    val tick = resumeTick.intValue
    val design = kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()

    // Real states for the preview; nothing is made up.
    LaunchedEffect(tick) {
        try { qv = QsReader.view(context) } catch (e: Exception) { MoteLog.w("Quick Settings editor read failed", e) }
    }

    MoteScreen(title = kind.title, onBack = onCancel) {
        SectionTitle("Preview (live states of this phone)")
        QsPreview(kind, cfg, qv)
        if (kind.designs.size > 1) {
            ChipRow { kind.designs.forEach { d -> MoteChip(d.title, d.id == cfg.design, { cfg = cfg.copy(design = d.id, color = 0) }) } }
        }
        design.note?.let { BodyText(it, subtle = true) }

        val v = qv
        if (v != null) {
            SectionTitle("What a tap does")
            MoteCard(Modifier.fillMaxWidth()) {
                val parsed = QsCatalog.parse(design.id)
                if (parsed != null) {
                    BodyText(describe(QsPlanner.tile(parsed.second, v, Build.VERSION.SDK_INT)), subtle = true)
                    if (v.state(parsed.second) == QsState.UNKNOWN) BodyText("Android does not let apps read this switch, so the tile says \"settings\" instead of guessing on or off.", subtle = true)
                } else when {
                    design.id.startsWith("alert") -> BodyText("Moves the ringer between silent, vibrate and sound. Silent needs Do Not Disturb access on Android 7 and newer; without it a tap opens that page.", subtle = true)
                    design.id.startsWith("volume") -> BodyText("Changes the media volume by one step. No permission needed.", subtle = true)
                    else -> BodyText(describe(QsPlanner.brightnessStep(true, v)) + (if (v.brightnessAuto) " Adaptive brightness is on, so Android may adjust it again." else ""), subtle = true)
                }
            }
            SectionTitle("Permissions (only asked when you use the control)")
            MoteCard(Modifier.fillMaxWidth()) {
                BodyText("Modify system settings: " + (if (v.canWriteSettings) "allowed" else "not allowed") + ". Needed for brightness and auto-rotate.", subtle = true)
                if (!v.canWriteSettings) { Spacer(Modifier.height(6.dp)); MoteButton("Open the page", { QsPanels.open(context, QsPanel.WRITE_SETTINGS) }, Modifier.fillMaxWidth(), outlined = true) }
                Spacer(Modifier.height(10.dp))
                BodyText("Do Not Disturb access: " + (if (v.policyAccess) "allowed" else "not allowed") + ". Needed to switch Do Not Disturb and to silence the ringer.", subtle = true)
                if (!v.policyAccess) { Spacer(Modifier.height(6.dp)); MoteButton("Open the page", { QsPanels.open(context, QsPanel.POLICY_ACCESS) }, Modifier.fillMaxWidth(), outlined = true) }
            }
        }
        BodyText("States are read when the widget refreshes: after a tap, shortly after a tile opens a settings screen, and at most every 30 minutes otherwise. If you change something somewhere else, tap the widget to refresh it.", subtle = true)

        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("Colour (Auto = the design's own colour)", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = cfg.color, onPick = { cfg = cfg.copy(color = it) }, allowAuto = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoteButton("Cancel", onCancel, Modifier.weight(1f), outlined = true)
            MoteButton("Save widget", { onSave(cfg) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun QsPreview(kind: GlassKind, cfg: GlassConfig, qv: QsView?) {
    val context = LocalContext.current
    val design = (kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()) as? BitmapDesign ?: return
    val bmp = remember(design.id, cfg.color, qv) {
        val first: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val color = if (cfg.color != 0) cfg.color else design.defaultColor
        val dd = DesignData(LocalDate.now(), 0, first, Locale.getDefault(), color, null, null, null, null, qv)
        val wPx = 640
        val hPx = (wPx * design.vh / design.vw).toInt()
        GlassRender.render(context, wPx, hPx, wPx / (design.vw * 0.85f), design.vw, design.vh) { sc -> design.draw(sc, dd) }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(), contentDescription = design.title,
            modifier = Modifier.fillMaxWidth(0.8f).aspectRatio(design.vw / design.vh), contentScale = ContentScale.Fit
        )
    }
}
