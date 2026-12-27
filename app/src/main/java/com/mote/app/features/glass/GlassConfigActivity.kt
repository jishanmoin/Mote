package com.mote.app.features.glass

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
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
import com.mote.app.features.weather.GeoResult
import com.mote.app.features.weather.WeatherRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

/**
 * Design picker for the new glass widgets. Previews are drawn by the same code that draws the
 * home-screen widget, with today's real date, so what you pick is what you get.
 */
class GlassConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish(); return
        }
        val kind = GlassKind.fromAppWidgetId(this, appWidgetId)
        if (kind == null) {
            finish(); return
        }

        val prefs = MotePrefs.get(this)
        val initialUi = runBlocking { prefs.ui.first() }
        val initial = runBlocking { GlassStore.get(this@GlassConfigActivity).config(appWidgetId) }
        val startDesign = kind.designs.firstOrNull { it.id == initial.design } ?: kind.designs.first()

        setContent {
            val ui by prefs.ui.collectAsStateWithLifecycle(initialValue = initialUi)
            MoteTheme(ui) {
                MoteBackground {
                    ConfigContent(
                        kind = kind,
                        initial = initial.copy(design = startDesign.id),
                        onCancel = { finish() },
                        onSave = { cfg -> save(kind, appWidgetId, cfg) }
                    )
                }
            }
        }
    }

    private fun save(kind: GlassKind, appWidgetId: Int, cfg: GlassConfig) {
        lifecycleScope.launch {
            try {
                GlassStore.get(this@GlassConfigActivity).save(appWidgetId, cfg.copy(monthOffset = 0))
                GlassMidnight.schedule(this@GlassConfigActivity)
                if (kind.isWeather) {
                    // The settings screen already downloaded the place if it could. If not, try again when a network is back.
                    WxRepository.schedulePeriodic(this@GlassConfigActivity)
                    val loc = cfg.loc
                    if (loc != null && WxStore.get(this@GlassConfigActivity).snapshot(loc.key) == null) {
                        WxRepository.enqueueNow(this@GlassConfigActivity)
                    }
                }
                val glanceId = GlanceAppWidgetManager(this@GlassConfigActivity).getGlanceIdBy(appWidgetId)
                kind.widget().update(this@GlassConfigActivity, glanceId)
            } catch (e: Exception) {
                MoteLog.w("Glass widget configuration save failed", e)
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

@Composable
private fun ConfigContent(
    kind: GlassKind,
    initial: GlassConfig,
    onCancel: () -> Unit,
    onSave: (GlassConfig) -> Unit
) {
    var cfg by remember { mutableStateOf(initial) }
    val selected = kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()
    val showsTime = selected is LiveDesign || (selected is BitmapDesign && selected.overlay != null)

    // ---- weather: place, units and the real cached data used for the previews ----
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<WxSnapshot?>(null) }
    var failed by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GeoResult>>(emptyList()) }
    val wxView: WxView? = if (!kind.isWeather) null else remember(snap, failed, cfg.fahrenheit, cfg.loc) {
        WxView(
            snap, System.currentTimeMillis(), cfg.fahrenheit, android.text.format.DateFormat.is24HourFormat(context),
            Locale.getDefault(), ZoneId.systemDefault(), failed, cfg.loc?.name ?: ""
        )
    }

    fun load(loc: WxLocation?) {
        if (loc == null) { snap = null; failed = false; return }
        scope.launch {
            busy = true
            val ok = WxRepository.refresh(context, loc, force = false)
            val store = WxStore.get(context)
            snap = store.snapshot(loc.key)
            failed = !ok
            status = if (snap == null) "Couldn't download the weather. Check your connection; the widget keeps trying in the background." else null
            busy = false
        }
    }

    fun pick(loc: WxLocation) {
        cfg = cfg.copy(loc = loc)
        results = emptyList()
        query = ""
        load(loc)
    }

    fun locate() {
        scope.launch {
            busy = true
            status = "Finding your position..."
            val loc = WxLocator.locate(context)
            busy = false
            if (loc == null) {
                status = "No position found. Check that location is switched on, or search for a city instead."
            } else {
                status = null
                pick(loc)
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else status = "Location permission was not granted. You can still search for a city."
    }

    if (kind.isWeather) LaunchedEffect(Unit) { load(cfg.loc) }

    MoteScreen(title = kind.title, onBack = onCancel) {
        if (kind.isWeather) {
            SectionTitle("Place")
            MoteCard(Modifier.fillMaxWidth()) {
                val loc = cfg.loc
                BodyText(
                    if (loc == null) "No place chosen yet."
                    else (if (loc.auto) "My location: " else "") + loc.name.ifBlank { "Selected place" },
                )
                Spacer(Modifier.height(10.dp))
                MoteButton(
                    text = "Use my location",
                    enabled = !busy,
                    onClick = {
                        if (WxLocator.hasPermission(context)) locate() else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                )
                Spacer(Modifier.height(6.dp))
                BodyText(
                    "Uses the approximate location, only while this screen is open or after you tap the widget. Mote never reads your location in the background; the widget keeps the last position until you tap it.",
                    subtle = true
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Or search for a city") }
                )
                Spacer(Modifier.height(8.dp))
                MoteButton(
                    text = if (busy) "Working..." else "Search",
                    enabled = !busy && query.trim().length >= 2,
                    outlined = true,
                    onClick = {
                        scope.launch {
                            busy = true
                            status = null
                            results = WeatherRepository.search(query)
                            if (results.isEmpty()) status = "No places found, or no internet connection."
                            busy = false
                        }
                    }
                )
                for (r in results) {
                    Spacer(Modifier.height(8.dp))
                    MoteChip(text = r.label, selected = false, onClick = { pick(WxLocation(false, r.name, r.lat, r.lon)) }, modifier = Modifier.fillMaxWidth())
                }
                status?.let {
                    Spacer(Modifier.height(8.dp))
                    BodyText(it, subtle = true)
                }
                wxView?.stampText?.let {
                    Spacer(Modifier.height(8.dp))
                    BodyText(it, subtle = true)
                }
            }
            SectionTitle("Units")
            MoteCard(Modifier.fillMaxWidth()) {
                ChipRow {
                    MoteChip("\u00B0C, km/h", !cfg.fahrenheit, { cfg = cfg.copy(fahrenheit = false) })
                    MoteChip("\u00B0F, mph", cfg.fahrenheit, { cfg = cfg.copy(fahrenheit = true) })
                }
            }
        }

        SectionTitle("Design")
        if (kind.isWeather) BodyText("Previews use the real weather of the chosen place.", subtle = true)
        kind.designs.forEach { d ->
            DesignCard(d, cfg, selected = d.id == cfg.design, wx = wxView, onClick = { cfg = cfg.copy(design = d.id, color = 0) })
        }

        MoteCard(Modifier.fillMaxWidth()) {
            BodyText("Colour (Auto = the design's own colour)", subtle = true)
            Spacer(Modifier.height(6.dp))
            ColorSwatches(selected = cfg.color, onPick = { cfg = cfg.copy(color = it) }, allowAuto = true)
            if (showsTime) {
                Spacer(Modifier.height(12.dp))
                BodyText("Time format", subtle = true)
                Spacer(Modifier.height(6.dp))
                ChipRow {
                    ClockFormat.values().forEach { f ->
                        MoteChip(f.label, cfg.clock == f, { cfg = cfg.copy(clock = f) })
                    }
                }
            }
            selected.note?.let {
                Spacer(Modifier.height(10.dp))
                BodyText(it, subtle = true)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoteButton("Cancel", onCancel, Modifier.weight(1f), outlined = true)
            MoteButton("Add widget", { onSave(cfg) }, Modifier.weight(1f), enabled = !kind.isWeather || cfg.loc != null)
        }
    }
}

@Composable
private fun DesignCard(design: GlassDesign, cfg: GlassConfig, selected: Boolean, wx: WxView?, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) Color(GlassColors.LIME) else Color(0x33FFFFFF), shape)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(design.title, color = Color.White, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        when (design) {
            is BitmapDesign -> {
                val color = if (cfg.color != 0 && selected) cfg.color else design.defaultColor
                val bmp = remember(design.id, color, wx) {
                    val wPx = 640
                    val hPx = (wPx * design.vh / design.vw).toInt()
                    val first: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
                    val data = DesignData(LocalDate.now(), 0, first, Locale.getDefault(), color, wx)
                    // Approximate density so the corner radius looks like it does on a real widget.
                    GlassRender.render(context, wPx, hPx, wPx / (design.vw * 0.85f), design.vw, design.vh, drawPanel = (design as? BitmapDesign)?.panel ?: true) { sc -> design.draw(sc, data) }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = design.title,
                        modifier = Modifier.fillMaxWidth().aspectRatio(design.vw / design.vh),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            is LiveDesign -> {
                val live = design.id == "cal_clock_live"
                val sample = SimpleDateFormat(if (live) "HH:mm" else "HHmm", Locale.getDefault()).format(Date())
                Box(
                    Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1B1B22)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        sample,
                        color = Color(if (cfg.color != 0 && selected) cfg.color else design.defaultColor),
                        fontSize = 48.sp,
                        fontFamily = FontFamily(Font(design.sampleFont))
                    )
                }
                BodyText(if (live) "Preview shows the time font only." else "Live clock: it ticks by itself on the home screen.", subtle = true)
            }
        }
    }
}
