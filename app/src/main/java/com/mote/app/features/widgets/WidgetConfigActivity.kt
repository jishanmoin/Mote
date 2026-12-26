package com.mote.app.features.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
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
import com.mote.app.core.design.SliderRow
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WidgetAppearance
import com.mote.app.core.preferences.WidgetConfig
import com.mote.app.core.preferences.WidgetPreset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.text.DateFormat
import java.util.Date

/**
 * Configuration screen shared by all ten widget types. Every widget instance stores its own
 * settings under its appWidgetId, so widgets are configured independently. Android launches this
 * screen when a widget is added and again when the user chooses "reconfigure".
 */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val type = WidgetType.fromAppWidgetId(this, appWidgetId)
        if (type == null) {
            finish()
            return
        }

        val prefs = MotePrefs.get(this)
        val initialUi = runBlocking { prefs.ui.first() }
        val initialConfig = runBlocking { prefs.widgetConfig(appWidgetId) }

        setContent {
            val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = initialUi)
            MoteTheme(ui) {
                MoteBackground {
                    ConfigContent(
                        type = type,
                        initial = initialConfig,
                        onCancel = { finish() },
                        onSave = { cfg -> save(type, appWidgetId, cfg) }
                    )
                }
            }
        }
    }

    private fun save(type: WidgetType, appWidgetId: Int, cfg: WidgetConfig) {
        lifecycleScope.launch {
            try {
                MotePrefs.get(this@WidgetConfigActivity).setWidgetConfig(appWidgetId, cfg)
                val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                type.widget().update(this@WidgetConfigActivity, glanceId)
            } catch (e: Exception) {
                MoteLog.w("Widget configuration save failed", e)
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

@Composable
private fun ConfigContent(
    type: WidgetType,
    initial: WidgetConfig,
    onCancel: () -> Unit,
    onSave: (WidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(initial) }
    val look = WidgetLook.from(context, cfg)

    MoteScreen(title = type.title, onBack = onCancel) {
        SectionTitle("Style preview")
        // A style swatch, not live data: shows background, corner radius, text colour and size.
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(look.cornerDp.dp))
                .background(look.bg)
                .padding(20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Column {
                Text(type.title.uppercase(), color = look.sub, fontSize = look.small)
                Text(
                    if (type == WidgetType.CLOCK) DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()) else "Aa 123",
                    color = look.text,
                    fontSize = look.big
                )
                Text("Layout: ${cfg.preset.label}", color = look.sub, fontSize = look.small)
            }
        }
        BodyText(
            "The home-screen widget shows real values. Light backgrounds with low opacity may need a custom text color.",
            subtle = true
        )

        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("Layout preset", subtle = true)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                WidgetPreset.values().forEach { p ->
                    MoteChip(p.label, cfg.preset == p, { cfg = cfg.copy(preset = p) })
                }
            }
            Spacer(Modifier.height(12.dp))
            BodyText("Appearance", subtle = true)
            Spacer(Modifier.height(6.dp))
            ChipRow {
                WidgetAppearance.values().forEach { a ->
                    MoteChip(a.label, cfg.appearance == a, { cfg = cfg.copy(appearance = a) })
                }
            }
            Spacer(Modifier.height(12.dp))
            SliderRow(
                label = "Background transparency",
                value = cfg.bgAlphaPct.toFloat(),
                onValueChange = { cfg = cfg.copy(bgAlphaPct = it.toInt()) },
                valueRange = 0f..100f,
                valueText = if (cfg.bgAlphaPct == 0) "Transparent" else "${cfg.bgAlphaPct}% opaque"
            )
            SliderRow(
                label = "Font size",
                value = cfg.fontSizeSp,
                onValueChange = { cfg = cfg.copy(fontSizeSp = it) },
                valueRange = 10f..24f,
                valueText = "${cfg.fontSizeSp.toInt()} sp"
            )
            SliderRow(
                label = "Corner radius",
                value = cfg.cornerDp.toFloat(),
                onValueChange = { cfg = cfg.copy(cornerDp = it.toInt()) },
                valueRange = 0f..40f,
                valueText = "${cfg.cornerDp} dp"
            )
            Spacer(Modifier.height(8.dp))
            BodyText("Text color", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = cfg.textColor, onPick = { cfg = cfg.copy(textColor = it) }, allowAuto = true)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoteButton("Cancel", onCancel, Modifier.weight(1f), outlined = true)
            MoteButton("Save", { onSave(cfg) }, Modifier.weight(1f))
        }
    }
}
